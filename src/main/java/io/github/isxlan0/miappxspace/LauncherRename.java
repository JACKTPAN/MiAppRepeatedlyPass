package io.github.isxlan0.miappxspace;

import android.app.Application;
import android.content.*;
import android.os.*;

/**
 * Runs in com.miui.home: receives clone rename/query broadcasts and keeps the
 * launcher-readable name map (CustomNames) in sync, then restarts the launcher
 * so icons pick up the new title.
 */
final class LauncherRename {
    static final String ACTION_RENAME="io.github.isxlan0.miappxspace.RENAME_CLONE";
    static final String ACTION_QUERY="io.github.isxlan0.miappxspace.QUERY_CLONE_NAME";
    static final String TOKEN="io.github.isxlan0.miappxspace.rename.v1";
    private static volatile boolean registered;

    static void install(ClassLoader loader)throws Throwable{
        if(registered)return;
        Hooks.hookAllMethods(Application.class,"attach",new HookCallback(){
            @Override protected void afterHookedMethod(Param m)throws Throwable{
                if(registered||m.args.length==0||!(m.args[0] instanceof Context))return;
                register((Context)m.args[0]);
            }
        });
    }

    private static synchronized void register(Context context){
        if(registered)return;
        try{
            IntentFilter filter=new IntentFilter(ACTION_RENAME);
            filter.addAction(ACTION_QUERY);
            context.registerReceiver(new BroadcastReceiver(){
                @Override public void onReceive(Context receiverContext,Intent intent){
                    if(intent==null||!TOKEN.equals(intent.getStringExtra("token")))return;
                    if(!trustedSender(this))return;
                    ResultReceiver reply=null;
                    try{reply=intent.getParcelableExtra("reply",ResultReceiver.class);}catch(Throwable ignored){}
                    final ResultReceiver result=reply;
                    final PendingResult pending=goAsync();
                    new Thread(()->{
                        try{handle(intent,result);}finally{pending.finish();}
                    },"MiAppRename").start();
                }
            },filter,Context.RECEIVER_EXPORTED);
            registered=true;
            Hooks.log(ProfileHook.TAG+": clone rename receiver registered");
        }catch(Throwable error){
            Hooks.log(ProfileHook.TAG+": clone rename receiver failed "+error);
        }
    }

    /** Root/system, or SecurityCore (which sends as its own uid, not 1000, on some ROMs). */
    private static boolean trustedSender(BroadcastReceiver receiver){
        int uid=-1;String sender=null;
        try{uid=(Integer)Reflect.call(receiver,"getSentFromUid");}catch(Throwable ignored){}
        try{sender=(String)Reflect.call(receiver,"getSentFromPackage");}catch(Throwable ignored){}
        return uid==0||uid==1000||"com.miui.securitycore".equals(sender);
    }

    private static void handle(Intent intent,ResultReceiver reply){
        try{
            String action=intent.getAction(),pkg=intent.getStringExtra("pkg");
            int user=intent.getIntExtra("user",-1);
            if(pkg==null||!Registry.PACKAGE.matcher(pkg).matches()||user<900||user>999)
                throw new IllegalArgumentException("Invalid rename target");
            if(ACTION_RENAME.equals(action))CustomNames.set(pkg,user,intent.getStringExtra("name"));
            else if(!ACTION_QUERY.equals(action))throw new IllegalArgumentException("Unknown action "+action);
            if(reply!=null){
                Bundle result=new Bundle();
                result.putString("name",CustomNames.get(pkg,user));
                reply.send(0,result);
            }
            if(ACTION_RENAME.equals(action))
                new Handler(Looper.getMainLooper()).postDelayed(
                        ()->android.os.Process.killProcess(android.os.Process.myPid()),600);
        }catch(Throwable error){
            if(reply!=null){
                Bundle result=new Bundle();
                result.putString("error",error.toString());
                reply.send(1,result);
            }
        }
    }
}
