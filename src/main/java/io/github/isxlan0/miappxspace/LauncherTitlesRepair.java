package io.github.isxlan0.miappxspace;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Process;
import android.os.SystemClock;
import java.io.File;
import java.util.*;

/**
 * Root repair of launcher icon titles: favorites rows for a clone carry the
 * package and {@code i.profile=<userId>;} in their intent; rewrite their title
 * while the launcher is stopped so it cannot overwrite the change.
 */
final class LauncherTitlesRepair {
    static final File DATABASES=new File("/data/user_de/0/com.miui.home/databases");

    static void databases(File dir,List<File> out)throws Exception{
        File[] files=dir.listFiles();
        if(files==null)return;
        for(File file:files){
            String path=file.getCanonicalPath();
            if(!path.startsWith(DATABASES.getCanonicalPath()+File.separator))
                throw new Exception("Path escaped: "+path);
            if(file.isDirectory())databases(file,out);
            else if(file.getName().startsWith("launcher")&&file.getName().endsWith(".db"))out.add(file);
        }
    }

    /** Row id -> current title for favorites rows that should show {@code title}. */
    static Map<Long,String> plan(SQLiteDatabase db,String pkg,int user,String title){
        Map<Long,String> rows=new LinkedHashMap<>();
        String profile="i.profile="+user+";";
        try(Cursor cursor=db.query("favorites",new String[]{"_id","intent","title"},
                "itemType=0 AND intent IS NOT NULL",null,null,null,null)){
            while(cursor.moveToNext()){
                String intent=cursor.getString(1);
                if(intent!=null&&intent.contains(pkg)&&intent.contains(profile)&&cursor.getLong(0)>=0){
                    String current=cursor.getString(2);
                    if(!title.equals(current))rows.put(cursor.getLong(0),current);
                }
            }
        }
        return rows;
    }

    static int apply(String pkg,int user,String title)throws Exception{
        if(Process.myUid()!=0)throw new SecurityException("Root required for launcher title repair");
        List<File> files=new ArrayList<>();
        databases(DATABASES,files);
        Collections.sort(files);
        Map<File,Map<Long,String>> planned=new LinkedHashMap<>();
        int total=0;
        for(File file:files){
            try(SQLiteDatabase db=SQLiteDatabase.openDatabase(file.getPath(),null,SQLiteDatabase.OPEN_READONLY)){
                Map<Long,String> rows=plan(db,pkg,user,title);
                if(!rows.isEmpty()){planned.put(file,rows);total+=rows.size();}
            }
        }
        if(total==0){
            System.out.println("No launcher title to repair for "+pkg+" user "+user);
            return 0;
        }
        boolean spawnerStopped=false;
        try{
            Control.run("/system/bin/am","force-stop","--user","0","com.miui.home");
            if("running".equals(Control.run("/system/bin/getprop","init.svc.hyos_spawner"))){
                Control.run("/system/bin/setprop","ctl.stop","hyos_spawner");
                spawnerStopped=true;
            }
            for(int attempt=0;;attempt++){
                if(new ProcessBuilder("/system/bin/pidof","com.miui.home").start().waitFor()!=0)break;
                if(attempt>=39)throw new Exception("Launcher still running; refusing database writes");
                SystemClock.sleep(100);
            }
            int updated=0;
            ContentValues values=new ContentValues();
            values.put("title",title);
            for(Map.Entry<File,Map<Long,String>> entry:planned.entrySet()){
                try(SQLiteDatabase db=SQLiteDatabase.openDatabase(entry.getKey().getPath(),null,SQLiteDatabase.OPEN_READWRITE)){
                    db.beginTransaction();
                    try{
                        for(Long id:entry.getValue().keySet())
                            updated+=db.update("favorites",values,"_id=?",new String[]{Long.toString(id)});
                        db.setTransactionSuccessful();
                    }finally{db.endTransaction();}
                }
            }
            System.out.println("Updated launcher titles: "+updated);
            return updated;
        }finally{
            if(spawnerStopped)try{Control.run("/system/bin/setprop","ctl.start","hyos_spawner");}
            catch(Exception e){System.err.println("hyos_spawner restart failed: "+e.getMessage());}
            try{Control.run("/system/bin/am","start","--user","0","-a","android.intent.action.MAIN",
                    "-c","android.intent.category.HOME");}
            catch(Exception e){System.err.println("Launcher restart failed: "+e.getMessage());}
        }
    }
}
