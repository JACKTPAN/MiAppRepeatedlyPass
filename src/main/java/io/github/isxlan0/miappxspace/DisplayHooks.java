package io.github.isxlan0.miappxspace;

import android.app.ActivityManager;
import android.content.*;
import android.content.pm.*;
import android.os.Binder;
import java.util.*;

/** Labels only copies returned to launcher/UI callers; stored package identity is unchanged. */
final class DisplayHooks {
    static Context context;
    private static volatile Properties nameCache;
    private static volatile long nameStamp;

    static boolean isClone(int id){return id==999||ProfileHook.extra(id);}
    static boolean uiCaller(){
        try{
            if(ProfileBackend.pm==null)ProfileBackend.pm=ProfileBackend.service("package","android.content.pm.IPackageManager");
            String[] names=(String[])Reflect.call(ProfileBackend.pm,"getPackagesForUid",Binder.getCallingUid());
            if(names!=null)for(String name:names)if(name!=null&&(name.equals("com.miui.home")||name.equals("com.android.systemui")||name.equals("com.miui.securitycore")||name.equals("com.miui.securitycenter")||name.equals("com.android.settings")))return true;
        }catch(Exception ignored){}
        return false;
    }
    static CharSequence baseLabel(String pkg)throws Exception{
        if(ProfileBackend.pm==null)ProfileBackend.pm=ProfileBackend.service("package","android.content.pm.IPackageManager");
        ApplicationInfo owner=(ApplicationInfo)Reflect.call(ProfileBackend.pm,"getApplicationInfo",pkg,0L,0);
        if(owner==null)return pkg;
        if(context==null)context=(Context)HookReflect.callMethod(HookReflect.callStaticMethod(Class.forName("android.app.ActivityThread"),"currentActivityThread"),"getSystemContext");
        CharSequence label=owner.loadLabel(context.getPackageManager());
        return label==null?pkg:label;
    }
    /** Registry properties, re-read only when clones.properties changes on disk. */
    static synchronized Properties registry(){
        long stamp=CloneRegistry.FILE.lastModified();
        if(nameCache==null||stamp!=nameStamp){
            try{nameCache=CloneRegistry.read();nameStamp=stamp;}catch(Exception ignored){}
        }
        return nameCache;
    }
    /** Custom clone name if one is set, else the numbered default label. */
    static CharSequence title(String pkg,int id)throws Exception{
        if(pkg==null)return "";
        Properties p=registry();
        String custom=null;
        if(p!=null)try{custom=CustomNames.sanitize(p.getProperty("name."+id+"."+pkg));}
        catch(Throwable ignored){}
        return custom!=null?custom:CloneSlots.label(baseLabel(pkg),id);
    }
    static ApplicationInfo app(ApplicationInfo original,int id)throws Exception{
        if(original==null)return null;
        ApplicationInfo copy=new ApplicationInfo(original);
        if(copy.packageName!=null){copy.nonLocalizedLabel=title(copy.packageName,id);copy.labelRes=0;}
        return copy;
    }
    static ActivityInfo activity(ActivityInfo original,int id)throws Exception{
        if(original==null)return null;
        ActivityInfo copy=new ActivityInfo(original);
        if(copy.packageName!=null){copy.nonLocalizedLabel=title(copy.packageName,id);copy.labelRes=0;}
        copy.applicationInfo=app(original.applicationInfo,id);return copy;
    }
    private static List<?> listOf(Object result){
        if(result==null)return null;
        if(result instanceof List)return (List<?>)result;
        try{Object list=Reflect.call(result,"getList");return list instanceof List?(List<?>)list:null;}
        catch(Throwable ignored){return null;}
    }
    static void install(ClassLoader loader)throws Throwable{
        Class<?> users=HookReflect.findClass("com.android.server.pm.UserManagerService",loader);
        Hooks.hookAllMethods(users,"hasBadge",new HookCallback(){
            @Override protected void afterHookedMethod(Param m){
                if(m.hasThrowable()||m.args.length==0||!(m.args[0] instanceof Integer))return;
                if(isClone((Integer)m.args[0]))m.setResult(false);
            }
        });
        Class<?> packages=HookReflect.findClass("com.android.server.pm.PackageManagerService$IPackageManagerImpl",loader);
        for(String method:new String[]{"getApplicationInfo","getActivityInfo","getPackageInfo"})Hooks.hookAllMethods(Reflect.declaringClass(packages,method),method,new HookCallback(){
            @Override protected void afterHookedMethod(Param m)throws Throwable{
                if(m.hasThrowable()||m.getResult()==null||!uiCaller())return;
                Object value=m.getResult();ApplicationInfo info=value instanceof ActivityInfo?((ActivityInfo)value).applicationInfo:value instanceof PackageInfo?((PackageInfo)value).applicationInfo:value instanceof ApplicationInfo?(ApplicationInfo)value:null;
                if(info==null||info.packageName==null||!isClone(info.uid/100000))return;
                int id=info.uid/100000;
                if(value instanceof PackageInfo){PackageInfo copy=ManagementHooks.copy((PackageInfo)value);copy.applicationInfo=app(info,id);m.setResult(copy);}
                else m.setResult(value instanceof ActivityInfo?activity((ActivityInfo)value,id):app(info,id));
            }
        });
        Class<?> launcher=HookReflect.findClass("com.android.server.pm.LauncherAppsService$LauncherAppsImpl",loader);
        HookCallback launcherLabels=new HookCallback(){
            @Override protected void afterHookedMethod(Param m)throws Throwable{
                if(m.hasThrowable()||m.getResult()==null)return;
                List<?> list=listOf(m.getResult());if(list==null)return;
                int patched=0;
                for(Object entry:list){
                    if(entry==null)continue;
                    ActivityInfo info=(ActivityInfo)Reflect.call(entry,"getActivityInfo");
                    if(info==null||info.applicationInfo==null||info.packageName==null)continue;
                    int id=info.applicationInfo.uid/100000;
                    if(isClone(id)){Reflect.field(entry,"mActivityInfo",activity(info,id));patched++;}
                }
                if(patched>0)Hooks.log(ProfileHook.TAG+": "+m.method.getName()+" patched="+patched);
            }
        };
        Hooks.hookAllMethods(launcher,"getLauncherActivities",launcherLabels);
        Hooks.hookAllMethods(launcher,"getActivityList",launcherLabels);
        Hooks.hookAllMethods(launcher,"getShortcutConfigActivities",launcherLabels);
        Hooks.hookAllMethods(launcher,"resolveActivity",new HookCallback(){
            @Override protected void afterHookedMethod(Param m)throws Throwable{
                if(m.hasThrowable()||!(m.getResult() instanceof ResolveInfo))return;
                ResolveInfo info=(ResolveInfo)m.getResult();
                if(info.activityInfo==null||info.activityInfo.applicationInfo==null||info.activityInfo.packageName==null)return;
                int id=info.activityInfo.applicationInfo.uid/100000;
                if(!isClone(id))return;
                info.activityInfo=activity(info.activityInfo,id);
                info.labelRes=0;info.nonLocalizedLabel=info.activityInfo.nonLocalizedLabel;
            }
        });
        Hooks.log(ProfileHook.TAG+": launcher hooks installed");
        try{
            Hooks.hookAllMethods(Reflect.declaringClass(packages,"queryIntentActivities"),"queryIntentActivities",new HookCallback(){
                @Override protected void afterHookedMethod(Param m)throws Throwable{
                    if(m.hasThrowable()||m.getResult()==null||!uiCaller())return;
                    List<?> list=listOf(m.getResult());if(list==null)return;
                    for(Object entry:list){
                        if(!(entry instanceof ResolveInfo))continue;
                        ResolveInfo info=(ResolveInfo)entry;
                        if(info.activityInfo==null||info.activityInfo.applicationInfo==null||info.activityInfo.packageName==null)continue;
                        int id=info.activityInfo.applicationInfo.uid/100000;
                        if(!isClone(id))continue;
                        CharSequence title=title(info.activityInfo.packageName,id);
                        info.labelRes=0;info.nonLocalizedLabel=title;
                        info.activityInfo.labelRes=0;info.activityInfo.nonLocalizedLabel=title;
                        info.activityInfo.applicationInfo.labelRes=0;
                        info.activityInfo.applicationInfo.nonLocalizedLabel=title;
                    }
                }
            });
        }catch(Throwable error){Hooks.log(ProfileHook.TAG+": queryIntentActivities hook unavailable: "+error);}
        Class<?> tasks=HookReflect.findClass("com.android.server.wm.ActivityTaskManagerService",loader);
        HookCallback taskLabels=new HookCallback(){
            @Override protected void afterHookedMethod(Param m)throws Throwable{
                if(m.hasThrowable()||m.getResult()==null||m.args.length==0)return;
                List<?> list=listOf(m.getResult());if(list==null)return;
                for(Object task:list){
                    if(task==null)continue;
                    int id=HookReflect.getIntField(task,"userId");if(!isClone(id))continue;
                    Intent base=(Intent)HookReflect.getObjectField(task,"baseIntent");
                    if(base==null||base.getComponent()==null||base.getComponent().getPackageName()==null)continue;
                    ActivityManager.TaskDescription old=(ActivityManager.TaskDescription)HookReflect.getObjectField(task,"taskDescription");
                    if(old==null)continue;
                    ActivityManager.TaskDescription copy=new ActivityManager.TaskDescription(old);
                    HookReflect.callMethod(copy,"setLabel",title(base.getComponent().getPackageName(),id));
                    HookReflect.setObjectField(task,"taskDescription",copy);
                }
            }
        };
        Hooks.hookAllMethods(tasks,"getRecentTasks",taskLabels);Hooks.hookAllMethods(tasks,"getTasks",taskLabels);
    }
}
