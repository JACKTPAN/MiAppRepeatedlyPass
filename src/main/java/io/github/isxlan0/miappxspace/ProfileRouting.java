package io.github.isxlan0.miappxspace;

import android.content.*;
import android.content.pm.ActivityInfo;
import android.os.Binder;

import java.util.*;

final class ProfileRouting {
    private static final CallingRelations relations=new CallingRelations();
    private static final ReturnRouteTokens returnTokens=new ReturnRouteTokens();
    static final String CACHED="android.intent.extra.xspace_cached_uid";
    static final String FORCE_ASK="io.github.isxlan0.miappxspace.force_ask";
    static final String RETURN_TOKEN="io.github.isxlan0.miappxspace.return_token";
    private static boolean clone(int user){return user==999||ProfileHook.extra(user);}
    static boolean crossUser(int from,int to){
        return (from==0||clone(from))&&(to==0||clone(to))&&(ProfileHook.extra(from)||ProfileHook.extra(to));
    }
    private static void prepare(Object manager,Intent intent,int caller)throws Exception{
        Class<?> compat=HookReflect.findClass("miui.securityspace.XSpaceIntentCompat",manager.getClass().getClassLoader());
        HookReflect.callStaticMethod(compat,"prepareToLeaveUser",intent,caller);
    }
    static boolean listed(Class<?> c,String field,String value)throws Exception{
        Object set=HookReflect.getStaticObjectField(c,field);return set instanceof Collection&&((Collection<?>)set).contains(value);
    }
    static void check(HookCallback.Param m)throws Throwable{
        Intent intent=(Intent)m.args[2];ActivityInfo info=(ActivityInfo)m.args[1];
        int target=(Integer)m.args[5],caller=RoutingIdentity.user((Integer)m.args[7]);String calling=(String)m.args[6];
        boolean targetExtra=ProfileHook.extra(target),callerExtra=ProfileHook.extra(caller);
        if(caller!=0&&caller!=999&&!callerExtra)return;
        if(intent==null)return;
        String pkg=info!=null?info.packageName:intent.getComponent()!=null?intent.getComponent().getPackageName():intent.getPackage();
        if(pkg==null||pkg.equals(calling)||!Boolean.TRUE.equals(Reflect.call(m.thisObject,"isPublicIntent",intent,calling,info))){if(targetExtra||callerExtra)m.setResult(intent);return;}
        long token=Binder.clearCallingIdentity();int[] ids;boolean sourceHasClone=false;
        try{
            if(ProfileBackend.pm==null)ProfileBackend.pm=ProfileBackend.service("package","android.content.pm.IPackageManager");
            if(ProfileBackend.ums==null)ProfileBackend.ums=ProfileBackend.service("user","android.os.IUserManager");
            ids=ProfileBackend.instances(pkg,CloneRegistry.read());
            if(caller==0&&calling!=null)for(int id:ProfileBackend.instances(calling,CloneRegistry.read()))if(clone(id))sourceHasClone=true;
        }finally{Binder.restoreCallingIdentity(token);}
        boolean hasClone=false;for(int id:ids)if(clone(id))hasClone=true;
        if(!hasClone&&!sourceHasClone&&!clone(caller)&&!clone(target))return;
        // Login/payment launched from inside a clone must stay in that clone when the
        // target app exists there: no resolver prompt, no fall-through to the owner
        // space (which mixes accounts and breaks payment callbacks). Remember the
        // relation so the return intent lands back in the originating clone.
        if(clone(caller)&&CloneSlots.contains(ids,caller)&&!ManagementIntent.supported(intent)
                &&!intent.hasExtra("android.intent.extra.xspace_userid_selected")){
            prepare(m.thisObject,intent,caller);
            relations.remember(calling,caller,pkg,caller,android.os.SystemClock.elapsedRealtime());
            intent.putExtra(CACHED,caller);m.setResult(intent);return;
        }
        // ManagementRouting preserves the target UID when launching owner-only Settings.
        if(ManagementIntent.supported(intent)){m.setResult(intent);return;}
        if(intent.hasExtra("android.intent.extra.xspace_userid_selected")){
            intent.removeExtra("android.intent.extra.xspace_resolve_intent_again");
            Reflect.call(intent,"removeLaunchSecurityProtection");
            prepare(m.thisObject,intent,caller);
            if(CloneSlots.contains(ids,target))relations.remember(calling,caller,pkg,target,android.os.SystemClock.elapsedRealtime());
            m.setResult(intent);
            return;
        }
        if((intent.getFlags()&1048576)!=0||Intent.ACTION_MAIN.equals(intent.getAction())&&intent.hasCategory(Intent.CATEGORY_LAUNCHER)){
            if(targetExtra||callerExtra)m.setResult(intent);return;
        }
        Class<?> manager=m.thisObject.getClass();String action=intent.getAction();
        if((listed(manager,"sCrossUserCallingPackagesWhiteList",calling)&&!listed(manager,"sPublicActionList",action))||listed(manager,"sCrossUserAimPackagesWhiteList",pkg)){
            // Whitelisted cross-user calls (login/payment SDKs) previously returned the
            // intent untouched, so the ROM routed them to the owner space. Pin the
            // destination to the caller's clone when that instance exists.
            if(clone(caller)&&CloneSlots.contains(ids,caller)){
                prepare(m.thisObject,intent,caller);
                relations.remember(calling,caller,pkg,caller,android.os.SystemClock.elapsedRealtime());
                intent.putExtra(CACHED,caller);
            }
            if(targetExtra||callerExtra)m.setResult(intent);return;
        }
        long now=android.os.SystemClock.elapsedRealtime();
        int cached=returnTokens.lookup(intent.getStringExtra(RETURN_TOKEN),calling,caller,pkg,now);
        if(cached==CallingRelations.NONE){
            intent.removeExtra(RETURN_TOKEN);
            cached=relations.take(calling,caller,pkg,now);
            if(cached>=0&&CloneSlots.contains(ids,cached))intent.putExtra(RETURN_TOKEN,returnTokens.issue(calling,caller,pkg,cached,now));
        }
        if(cached!=CallingRelations.NONE&&CloneSlots.contains(ids,cached)){
            prepare(m.thisObject,intent,caller);intent.putExtra(CACHED,cached);m.setResult(intent);return;
        }
        if(ids.length>1&&hasClone){
            boolean auth=intent.hasExtra("android.intent.extra.auth_to_call_xspace")&&Boolean.TRUE.equals(Reflect.call(m.thisObject,"checkCallXSpacePermission",calling));
            // Keep privileged OS launches and hidden-app policy; third-party SDKs
            // use the same resolver as every other app, regardless of brand or action.
            if(auth||Boolean.TRUE.equals(Reflect.call(m.thisObject,"isHideApp",pkg))){
                if(clone(caller)&&CloneSlots.contains(ids,caller)){
                    prepare(m.thisObject,intent,caller);
                    relations.remember(calling,caller,pkg,caller,android.os.SystemClock.elapsedRealtime());
                    intent.putExtra(CACHED,caller);
                }
                m.setResult(intent);return;
            }
            Intent resolver=(Intent)Reflect.call(m.thisObject,"getResolverActivity",intent,pkg,(Integer)m.args[4],calling);
            resolver.putExtra("io.github.isxlan0.miappxspace.source_user",caller);
            resolver.putExtra(FORCE_ASK,cached==CallingRelations.AMBIGUOUS);
            resolver.putExtra("android.intent.extra.xspace_cached_uid",0);
            android.util.Log.i(ProfileHook.TAG,"Native resolver for "+pkg+" instances="+Arrays.toString(ids)+" from="+caller);
            m.setResult(resolver);return;
        }
        if(ids.length==1&&ids[0]==0){
            prepare(m.thisObject,intent,caller);
            relations.remember(calling,caller,pkg,0,android.os.SystemClock.elapsedRealtime());
            intent.putExtra(CACHED,0);m.setResult(intent);
        }else if(targetExtra||callerExtra)m.setResult(intent);
    }

    static void resolve(HookCallback.Param m)throws Throwable{
        Intent intent=(Intent)m.args[1];if(intent==null)return;
        int target=(Integer)m.args[6],caller=RoutingIdentity.user((Integer)m.args[8]);
        int cached=intent.getIntExtra(CACHED,CallingRelations.NONE);
        if(!ProfileHook.extra(target)&&!ProfileHook.extra(caller)&&!ProfileHook.extra(cached))return;
        if(cached==CallingRelations.NONE){m.setResult(m.args[0]);return;}
        if(cached!=0&&!clone(cached))return;
        // The ROM returns early for 997/998 before consuming the cached destination.
        // Invoke its existing resolver with the real destination; never pretend it is 999.
        int callingUid=Binder.getCallingUid();long token=Binder.clearCallingIdentity();
        try{
            intent.removeExtra(CACHED);
            Object info=Reflect.call(m.thisObject,"resolveActivity",intent,m.args[2],m.args[4],m.args[5],m.args[3],cached,callingUid,m.args[9]);
            m.setResult(info);
        }finally{Binder.restoreCallingIdentity(token);}
    }
}
