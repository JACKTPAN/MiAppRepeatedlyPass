package io.github.isxlan0.miappxspace;

import java.util.*;

/** Short-lived return routes, isolated by the actual user of the authorization app. */
final class CallingRelations {
    static final int NONE=-10000;
    static final int AMBIGUOUS=-10001;
    private static final long TTL=30*60*1000L;
    private final LinkedHashMap<String,Map<Integer,Long>> routes=new LinkedHashMap<>();
    private static String key(String callee,int calleeUser,String origin){return calleeUser+":"+callee+":"+origin;}
    synchronized void remember(String origin,int originUser,String callee,int calleeUser,long now){
        prune(now);
        routes.computeIfAbsent(key(callee,calleeUser,origin),k->new HashMap<>()).put(originUser,now);
        while(routes.size()>256)routes.remove(routes.keySet().iterator().next());
    }
    synchronized int take(String callee,int calleeUser,String origin,long now){
        prune(now);String key=key(callee,calleeUser,origin);Map<Integer,Long> pending=routes.get(key);
        // Two outstanding logins to the same provider instance cannot be disambiguated
        // from package names alone. Let the user choose instead of guessing a clone.
        if(pending==null)return NONE;
        routes.remove(key);return pending.size()==1?pending.keySet().iterator().next():AMBIGUOUS;
    }
    private void prune(long now){
        for(Iterator<Map<Integer,Long>> it=routes.values().iterator();it.hasNext();){
            Map<Integer,Long> pending=it.next();pending.values().removeIf(time->now-time>=TTL||now<time);
            if(pending.isEmpty())it.remove();
        }
    }
}
