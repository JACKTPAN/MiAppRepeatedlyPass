package io.github.isxlan0.miappxspace;

import java.util.*;

/** A system-owned token survives a ROM consent screen replaying the same return Intent. */
final class ReturnRouteTokens {
    private static final long TTL=10*60*1000L;
    private static final class Route {
        final String caller,target;final int callerUser,targetUser;final long time;
        Route(String caller,int callerUser,String target,int targetUser,long time){
            this.caller=caller;this.callerUser=callerUser;this.target=target;this.targetUser=targetUser;this.time=time;
        }
    }
    private final LinkedHashMap<String,Route> routes=new LinkedHashMap<>();
    synchronized String issue(String caller,int callerUser,String target,int targetUser,long now){
        prune(now);String token=UUID.randomUUID().toString();routes.put(token,new Route(caller,callerUser,target,targetUser,now));
        while(routes.size()>256)routes.remove(routes.keySet().iterator().next());return token;
    }
    synchronized int lookup(String token,String caller,int callerUser,String target,long now){
        prune(now);Route route=routes.get(token);
        return route!=null&&route.callerUser==callerUser&&Objects.equals(route.caller,caller)&&Objects.equals(route.target,target)
            ?route.targetUser:CallingRelations.NONE;
    }
    private void prune(long now){routes.values().removeIf(route->now<route.time||now-route.time>=TTL);}
}
