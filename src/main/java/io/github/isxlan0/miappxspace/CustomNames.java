package io.github.isxlan0.miappxspace;

import android.os.Process;
import android.system.Os;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Custom clone names shared with the launcher process, one per line:
 * {@code package<TAB>userId<TAB>name} in the launcher's device-encrypted files dir.
 * The registry (clones.properties) stays authoritative; this TSV is the copy the
 * launcher can read/write itself. Writes replace the file atomically.
 */
final class CustomNames {
    static final File DIRECTORY=new File("/data/user_de/0/com.miui.home/files");
    static final File FILE=new File(DIRECTORY,"miapp-custom-names.tsv");

    static String sanitize(String name){
        if(name==null)return null;
        String clean=name.replace('\t',' ').replace('\r',' ').replace('\n',' ').trim();
        if(clean.isEmpty())return null;
        if(clean.getBytes(StandardCharsets.UTF_8).length>4096)
            throw new IllegalArgumentException("名称过长（上限 4096 字节）");
        return clean;
    }

    private static int homeUid(){
        try{return Os.stat(DIRECTORY.getPath()).st_uid;}
        catch(Exception ignored){return 1000;}
    }

    static String get(String pkg,int user){
        String prefix=pkg+"\t"+user+"\t";
        try(BufferedReader in=new BufferedReader(new InputStreamReader(new FileInputStream(FILE),StandardCharsets.UTF_8))){
            for(String line;(line=in.readLine())!=null;)
                if(line.startsWith(prefix)){
                    String name=line.substring(prefix.length());
                    return name.isEmpty()?null:name;
                }
        }catch(IOException ignored){}
        return null;
    }

    /** Only root, the launcher itself, or system (1000) may edit the map. */
    static synchronized void set(String pkg,int user,String name)throws Exception{
        int uid=Process.myUid();
        if(uid!=0&&uid!=1000&&uid!=homeUid())
            throw new SecurityException("Only root, system, or the launcher process may edit clone names");
        if(!DIRECTORY.isDirectory())throw new IOException("Launcher files directory unavailable");
        String clean=sanitize(name),prefix=pkg+"\t"+user+"\t";
        TreeSet<String> lines=new TreeSet<>();
        try(BufferedReader in=new BufferedReader(new InputStreamReader(new FileInputStream(FILE),StandardCharsets.UTF_8))){
            for(String line;(line=in.readLine())!=null;)if(!line.startsWith(prefix))lines.add(line);
        }catch(IOException ignored){/* first write: no map yet */}
        if(clean!=null)lines.add(prefix+clean);
        writeAll(lines);
    }

    /** Full rebuild from the registry; root only (ProfileControl sync-names). */
    static synchronized void replaceAll(List<String> entries)throws Exception{
        if(Process.myUid()!=0)throw new SecurityException("Only root may rebuild the clone name map");
        if(!DIRECTORY.isDirectory())throw new IOException("Launcher files directory unavailable");
        writeAll(new TreeSet<>(entries));
    }

    private static void writeAll(TreeSet<String> lines)throws Exception{
        File temp=File.createTempFile("miapp-names-",".tmp",DIRECTORY);
        try{
            try(FileOutputStream out=new FileOutputStream(temp)){
                for(String line:lines)out.write((line+"\n").getBytes(StandardCharsets.UTF_8));
                out.getFD().sync();
            }
            if(Process.myUid()==0){
                int home=homeUid();
                Os.chown(temp.getPath(),home,home);
                try{HookReflect.callStaticMethod(Class.forName("android.os.SELinux"),"restorecon",temp.getPath());}
                catch(Throwable ignored){}
            }
            Os.chmod(temp.getPath(),0600);
            Os.rename(temp.getPath(),FILE.getPath());
        }finally{temp.delete();}
    }
}
