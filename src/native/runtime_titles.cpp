#include <android/log.h>
#include <cstdint>
#include <cstring>
#include <cstdlib>
#include <cstdio>
#include <cerrno>
#include <mutex>
#include <string>
#include <unordered_map>
#include <vector>
#include <sys/stat.h>
#include <sys/mman.h>
#include <unistd.h>
#include "native_layout.h"

extern "C" bool Security_is_xspace_user_id(int32_t);
using GetText=void(*)(uint64_t*,const char*,size_t,int32_t);
using GetUser=void*(*)(void*);
using GetId=int32_t(*)(void*);
static GetText getText=nullptr;
static GetUser getUser=nullptr;
static GetId getId=nullptr;
using Encode=void(*)(void*,void*);
static Encode encode=nullptr;
#ifndef MIAPP_OWNER_LABELS_PATH
#define MIAPP_OWNER_LABELS_PATH "/data/user_de/0/com.miui.home/files/miapp-owner-labels.tsv"
#endif
#ifndef MIAPP_CUSTOM_NAMES_PATH
#define MIAPP_CUSTOM_NAMES_PATH "/data/user_de/0/com.miui.home/files/miapp-custom-names.tsv"
#endif

// Fixed clone users 991..999 (999 is the system XSpace, 998..991 are the
// module slots). Display suffix is 1001-user: 999->2 ... 991->10.
static bool clone_user(int32_t user){return user>=991&&user<=999;}

// A TSV cache invalidated by a multi-field stat stamp, not inode alone:
// atomic-rename publishers can reuse an inode, and in-place rewrites keep it,
// so device/inode/size/mtime/ctime (with nanoseconds) must all match.
struct FileStamp{
    dev_t device=0;ino_t inode=0;off_t size=0;
    int64_t mtimeSec=0,mtimeNsec=0,ctimeSec=0,ctimeNsec=0;
    bool operator==(const FileStamp& other)const{
        return device==other.device&&inode==other.inode&&size==other.size&&
               mtimeSec==other.mtimeSec&&mtimeNsec==other.mtimeNsec&&
               ctimeSec==other.ctimeSec&&ctimeNsec==other.ctimeNsec;
    }
};
struct TsvCache{
    std::mutex mutex;
    std::unordered_map<std::string,std::string> entries;
    FileStamp stamp;
    bool loaded=false;
};
static TsvCache ownerLabels;
static TsvCache customNames;

// Reload `cache` from `path` when its stamp changed. `parse` turns one
// NUL-terminated, newline-stripped line into a key/value pair (false = skip).
template<class Parse>
static void refresh_cache(TsvCache& cache,const char* path,Parse parse){
    struct stat state{};
    if(stat(path,&state)){
        // A deleted file must drop its entries (e.g. all custom names cleared);
        // other errors keep the last good copy and retry on the next lookup.
        if(errno==ENOENT){cache.entries.clear();cache.loaded=false;cache.stamp=FileStamp{};}
        return;
    }
    FileStamp current{state.st_dev,state.st_ino,state.st_size,
                      static_cast<int64_t>(state.st_mtim.tv_sec),static_cast<int64_t>(state.st_mtim.tv_nsec),
                      static_cast<int64_t>(state.st_ctim.tv_sec),static_cast<int64_t>(state.st_ctim.tv_nsec)};
    if(cache.loaded&&current==cache.stamp)return;
    FILE* file=std::fopen(path,"r");
    if(!file)return; // Keep the old copy; stamp stays stale so we retry.
    std::unordered_map<std::string,std::string> next;char line[8192];
    while(std::fgets(line,sizeof(line),file)){
        size_t n=std::strlen(line);
        while(n&&(line[n-1]=='\n'||line[n-1]=='\r'))line[--n]=0;
        std::string key,value;
        if(parse(line,key,value))next.emplace(std::move(key),std::move(value));
    }
    std::fclose(file);
    cache.entries.swap(next);cache.stamp=current;cache.loaded=true;
}

// Owner labels: "package\tlabel".
static std::string owner_label(const std::string& package){
    std::lock_guard<std::mutex> guard(ownerLabels.mutex);
    refresh_cache(ownerLabels,MIAPP_OWNER_LABELS_PATH,
        [](char* line,std::string& key,std::string& value){
            char* tab=std::strchr(line,'\t');if(!tab||tab==line)return false;*tab++=0;
            size_t n=std::strlen(tab);if(!n||n>=4096)return false;
            key=line;value=tab;return true;
        });
    auto found=ownerLabels.entries.find(package);
    return found==ownerLabels.entries.end()?std::string():found->second;
}

// Custom clone names: "package\tuser\tname", keyed by "package\tuser".
// The name is used verbatim (it may itself contain tabs); no suffix is added.
static bool custom_name(const std::string& package,int32_t user,std::string& out){
    std::lock_guard<std::mutex> guard(customNames.mutex);
    refresh_cache(customNames,MIAPP_CUSTOM_NAMES_PATH,
        [](char* line,std::string& key,std::string& value){
            char* first=std::strchr(line,'\t');if(!first||first==line)return false;
            char* second=std::strchr(first+1,'\t');if(!second||second==first+1)return false;
            *first=0;*second++=0;
            char* end=nullptr;long parsed=std::strtol(first+1,&end,10);
            if(!end||*end||parsed<0||parsed>100000)return false;
            size_t n=std::strlen(second);if(!n||n>=4096)return false;
            key=std::string(line)+'\t'+std::to_string(parsed);value=second;return true;
        });
    auto found=customNames.entries.find(package+'\t'+std::to_string(user));
    if(found==customNames.entries.end())return false;
    out=found->second;return true;
}

static bool valid_string(const uint64_t* s,size_t bound){
    return s[0]!=UINT64_MAX&&s[0]<=bound&&s[2]&&s[2]<=s[0]&&s[1]>=4096;
}
// An Option<String> slot is [capacity,pointer,length]; capacity UINT64_MAX is
// None. A Some slot is only touched when it looks like a real owned string.
static bool slot_replaceable(const uint8_t* slot){
    uint64_t old[3];std::memcpy(old,slot,24);
    if(old[0]==UINT64_MAX)return true;
    return old[0]<=65536&&old[2]<=old[0]&&(!old[0]||old[1]>=4096);
}
// Replace one slot with a fresh allocation holding `title`. `freed` records
// old pointers already released for this item: the +0x30/+0x48 slots can
// share one allocation, and freeing it twice (or freeing a pointer the new
// allocation just reused) corrupts the heap and crashes the launcher.
static void replace_owned(uint8_t* slot,const std::string& title,std::vector<uint64_t>& freed){
    uint64_t old[3];std::memcpy(old,slot,24);
    size_t n=title.size();
    auto data=static_cast<char*>(std::malloc(n?n:1));if(!data)return;
    std::memcpy(data,title.data(),n);
    if(old[0]!=UINT64_MAX&&old[0]&&old[1]>=4096&&
       old[1]!=reinterpret_cast<uint64_t>(data)){
        bool seen=false;
        for(uint64_t pointer:freed)seen|=pointer==old[1];
        if(!seen){freed.push_back(old[1]);std::free(reinterpret_cast<void*>(old[1]));}
    }
    const uint64_t out[]={n,reinterpret_cast<uint64_t>(data),n};std::memcpy(slot,out,24);
}
static void numbered_item(void* item,void* serializer){
    auto bytes=static_cast<uint8_t*>(item);uint32_t tag;int32_t user;
    std::memcpy(&tag,bytes+0x200,4);std::memcpy(&user,bytes+0x204,4);
    // tag==1 is the only variant whose +0x30/+0x48 slots are title strings;
    // patching other variants frees non-string fields. Never skip this check.
    if(tag==1&&clone_user(user)&&Security_is_xspace_user_id(user)){
        uint64_t pkg[3];std::memcpy(pkg,bytes+0x60,24);
        if(valid_string(pkg,4096)&&slot_replaceable(bytes+0x30)&&slot_replaceable(bytes+0x48)){
            std::string package(reinterpret_cast<const char*>(pkg[1]),pkg[2]);
            std::string title;
            if(!custom_name(package,user,title)){
                auto name=owner_label(package);
                if(!name.empty())title=name+std::to_string(1001-user);
            }
            if(!title.empty()){
                std::vector<uint64_t> freed;
                replace_owned(bytes+0x30,title,freed);
                replace_owned(bytes+0x48,title,freed);
            }
        }
    }
    // SseEncode consumes all owned strings. Each replacement has its own native
    // allocation; package, intent, real user ID, and every other field are intact.
    encode(item,serializer);
}

static void numbered_activity(uint64_t* out,const char* package,size_t length,int32_t resource,void* info){
    getText(out,package,length,resource);
    if(!info)return;
    void* handle=getUser(info);if(!handle)return;
    int32_t user=getId(handle);
    if(!clone_user(user)||!Security_is_xspace_user_id(user))return;
    // Original get_text returns an owned Option<String> [capacity,pointer,length]
    // in the current locale. The bridge consumes and frees it after serialization.
    // A custom name replaces the resource label verbatim; otherwise the clone
    // number (1001-user, so 991->"10") is appended to the resource label.
    std::string custom;
    bool hasCustom=package&&length&&length<4096&&
                   custom_name(std::string(package,length),user,custom);
    bool none=out[0]==UINT64_MAX;
    if(!none&&(out[0]>65536||out[2]>out[0]||(out[0]&&out[1]<4096)))return;
    if(none&&!hasCustom)return;
    if(!none&&!hasCustom&&!out[2])return;
    std::string suffix=std::to_string(1001-user);
    size_t size=hasCustom?custom.size():(none?0:out[2])+suffix.size();
    auto title=static_cast<char*>(std::malloc(size?size:1));if(!title)return;
    if(hasCustom)std::memcpy(title,custom.data(),size);
    else{
        if(!none)std::memcpy(title,reinterpret_cast<void*>(out[1]),out[2]);
        std::memcpy(title+size-suffix.size(),suffix.data(),suffix.size());
    }
    if(!none&&out[0]&&out[1]!=reinterpret_cast<uint64_t>(title))
        std::free(reinterpret_cast<void*>(out[1]));
    out[0]=size;out[1]=reinterpret_cast<uint64_t>(title);out[2]=size;
    static unsigned logs=0;
    if(__atomic_fetch_add(&logs,1,__ATOMIC_RELAXED)<24)
        __android_log_print(ANDROID_LOG_INFO,"MiAppRuntimeTitles","Activity label user=%d package=%.*s title=%.*s%s",user,
                            static_cast<int>(length),package,static_cast<int>(size),title,
                            hasCustom?" (custom)":"");
}

static bool branch(uintptr_t from,uintptr_t to,uint32_t* out){
    int64_t delta=static_cast<int64_t>(to)-static_cast<int64_t>(from);
    if((delta&3)||delta<-(1LL<<27)||delta>=(1LL<<27))return false;
    *out=0x14000000|(static_cast<uint32_t>(delta/4)&0x03ffffff);return true;
}

bool miapp_install_runtime_titles(uintptr_t base){
    uintptr_t call=base+miapp_layout.titleCall;
    // Validate the exact get_text BL and the following load of Option<String>.
    const auto& pinned=miapp_layout.titleExpected;
    if(std::memcmp(reinterpret_cast<void*>(call),pinned,sizeof(pinned))){
        __android_log_print(ANDROID_LOG_ERROR,"MiAppRuntimeTitles","Activity label bridge mismatch");return false;
    }
    uintptr_t entry=base+miapp_layout.encode;
    const auto& entryPinned=miapp_layout.encodeExpected;
    if(std::memcmp(reinterpret_cast<void*>(entry),entryPinned,sizeof(entryPinned)))return false;
    size_t size=sysconf(_SC_PAGESIZE);uintptr_t page=call&~(size-1);uint32_t* thunk=nullptr;
    for(uintptr_t distance=size;distance<0x07000000&&!thunk;distance+=size){
        const int signs[]={1,-1};
        for(int sign:signs){
            uintptr_t at=page+sign*distance;
            void* p=mmap(reinterpret_cast<void*>(at),size,PROT_READ|PROT_WRITE,
                         MAP_PRIVATE|MAP_ANONYMOUS|MAP_FIXED_NOREPLACE,-1,0);
            if(p==MAP_FAILED)continue;
            if(reinterpret_cast<uintptr_t>(p)==at){thunk=static_cast<uint32_t*>(p);break;}
            munmap(p,size);
        }
    }
    if(!thunk)return false;
    // BL preserves the caller's return address. Capture internal info from x23
    // as the fifth C argument, then tail-call the wrapper through x16.
    const uint32_t ops[]={0xf94002e4,0x58000070,0xd61f0200,0xd503201f};
    std::memcpy(thunk,ops,sizeof(ops));auto hook=numbered_activity;std::memcpy(thunk+4,&hook,8);
    thunk[8]=0x58000050;thunk[9]=0xd61f0200;auto itemHook=numbered_item;std::memcpy(thunk+10,&itemHook,8);
    thunk[16]=entryPinned[0];uint32_t redirect=0,itemRedirect=0;
    if(!branch(call,reinterpret_cast<uintptr_t>(thunk),&redirect)||
       !branch(entry,reinterpret_cast<uintptr_t>(thunk+8),&itemRedirect)||
       !branch(reinterpret_cast<uintptr_t>(thunk+17),entry+4,thunk+17)){munmap(thunk,size);return false;}
    redirect|=0x80000000;
    __builtin___clear_cache(reinterpret_cast<char*>(thunk),reinterpret_cast<char*>(thunk)+72);
    if(mprotect(thunk,size,PROT_READ|PROT_EXEC)||mprotect(reinterpret_cast<void*>(page),size,PROT_READ|PROT_WRITE|PROT_EXEC)){
        munmap(thunk,size);return false;
    }
    getText=reinterpret_cast<GetText>(base+miapp_layout.getText);
    getUser=reinterpret_cast<GetUser>(base+miapp_layout.getUser);
    getId=reinterpret_cast<GetId>(base+miapp_layout.getId);
    encode=reinterpret_cast<Encode>(thunk+16);
    uintptr_t itemPage=entry&~(size-1);
    if(mprotect(reinterpret_cast<void*>(itemPage),size,PROT_READ|PROT_WRITE|PROT_EXEC)){
        mprotect(reinterpret_cast<void*>(page),size,PROT_READ|PROT_EXEC);munmap(thunk,size);return false;
    }
    __atomic_store_n(reinterpret_cast<uint32_t*>(entry),itemRedirect,__ATOMIC_RELEASE);
    __builtin___clear_cache(reinterpret_cast<char*>(entry),reinterpret_cast<char*>(entry)+4);
    __atomic_store_n(reinterpret_cast<uint32_t*>(call),redirect,__ATOMIC_RELEASE);
    __builtin___clear_cache(reinterpret_cast<char*>(call),reinterpret_cast<char*>(call)+4);
    mprotect(reinterpret_cast<void*>(page),size,PROT_READ|PROT_EXEC);
    mprotect(reinterpret_cast<void*>(itemPage),size,PROT_READ|PROT_EXEC);
    __android_log_print(ANDROID_LOG_INFO,"MiAppRuntimeTitles","Native activity labels active: 999=2, 998=3, ..., 991=10; custom names supported");return true;
}
