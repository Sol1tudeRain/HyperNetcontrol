package local.hypernet.control;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public final class Rules extends ContentProvider {
 static final String CHAIN="HNC_APP_NET";
 static final Object LOCK=new Object();
 static final Map<String,Request> REQUESTS=new HashMap<>();
 static final class Request {
  final String pkg;final int uid;final long expires=SystemClock.elapsedRealtime()+90000;
  boolean claimed,done;String error;Request(String p,int u){pkg=p;uid=u;}
 }
 static SharedPreferences ownership(Context c){return c.createDeviceProtectedStorageContext().getSharedPreferences("ownership_v21",0);}
 static boolean owns(Context c,String p,int u){return ownership(c).getBoolean(key(p,u),false);}
 static String request(String p,int u){
  synchronized(REQUESTS){REQUESTS.values().removeIf(r->r.expires<SystemClock.elapsedRealtime());String t=UUID.randomUUID().toString();REQUESTS.put(t,new Request(p,u));return t;}
 }
 static Request status(String t){synchronized(REQUESTS){return REQUESTS.get(t);}}
 static void forget(String t){synchronized(REQUESTS){REQUESTS.remove(t);}}
 
 static SharedPreferences prefs(Context c){return c.createDeviceProtectedStorageContext().getSharedPreferences("rules",0);}
 static boolean eligible(Context c,String p,int uid){
  if(p==null||"local.hypernet.control".equals(p)||"com.miui.securitycenter".equals(p)||!p.matches("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)*")||uid<10000||uid>19999)return false;
  try {String[] a=c.getPackageManager().getPackagesForUid(uid);return a!=null&&a.length==1&&p.equals(a[0])&&c.getPackageManager().getApplicationInfo(p,0).uid==uid;}catch(Exception e){return false;}
 }
 static String key(String p,int uid){return uid+":"+p;}
 static String root(String cmd)throws Exception{
  java.lang.Process p=new ProcessBuilder("su","-c",cmd).redirectErrorStream(true).start();
  ByteArrayOutputStream b=new ByteArrayOutputStream();
  Thread t=new Thread(()->{try(InputStream in=p.getInputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)if(b.size()<65536)b.write(buf,0,n);}catch(Exception ignored){}});
  t.setDaemon(true);t.start();
  if(!p.waitFor(20,TimeUnit.SECONDS)){p.destroyForcibly();throw new IOException("Root 命令超时");}
  t.join(1000);String out=b.toString("UTF-8");
  if(p.exitValue()!=0)throw new IOException(out.trim().isEmpty()?"Root 命令失败":out.trim());return out;
 }
 static Map<String,Integer> load(Context c){
  Map<String,Integer> r=new TreeMap<>();
  for(Map.Entry<String,?> e:prefs(c).getAll().entrySet())if(e.getValue() instanceof Integer){
   String[] a=e.getKey().split(":",2);
   try{int uid=Integer.parseInt(a[0]);int m=(Integer)e.getValue();if(a.length==2&&m>=0&&m<=3&&eligible(c,a[1],uid))r.put(e.getKey(),m);}catch(Exception ignored){}
  }return r;
 }
 static String script(Map<String,Integer> r){
  StringBuilder s=new StringBuilder("set -e\n"), rules=new StringBuilder("*filter\n:"+CHAIN+" - [0:0]\n-F "+CHAIN+"\n");
  for(Map.Entry<String,Integer> e:r.entrySet()){
   int mask=e.getValue();if(mask==0)continue;String uid=e.getKey().split(":",2)[0];
   String prefix="-A "+CHAIN+" -m owner --uid-owner "+uid;
   if(mask==3)rules.append(prefix).append(" ! -o lo -j REJECT\n");
   else for(String iface:mask==1?new String[]{"wlan+","swlan+","wifi+","v4-wlan+"}:new String[]{"rmnet+","ccmni+","wwan+","pdp+","v4-rmnet+","v4-ccmni+","v4-wwan+"})rules.append(prefix).append(" -o ").append(iface).append(" -j REJECT\n");
  }
  rules.append("COMMIT\n");
  for(String bin:new String[]{"iptables","ip6tables"}){
   s.append(bin).append("-restore -w 4 --noflush <<'HNC_RULES'\n").append(rules).append("HNC_RULES\n");
   s.append(bin).append(" -w 4 -C OUTPUT -j ").append(CHAIN).append(" 2>/dev/null || ").append(bin).append(" -w 4 -I OUTPUT 1 -j ").append(CHAIN).append("\n");
  }return s.toString();
 }
 static void apply(Map<String,Integer> before,Map<String,Integer> after,boolean restore)throws Exception{
  StringBuilder s=new StringBuilder(script(after));boolean any=after.containsValue(3);
  if(any)s.append("cmd connectivity set-chain3-enabled true\n");
  Set<String> keys=new TreeSet<>(before.keySet());keys.addAll(after.keySet());
  for(String k:keys){int old=before.getOrDefault(k,0), now=after.getOrDefault(k,0);String pkg=k.split(":",2)[1];
   if(now==3&&(restore||old!=3)||old==3&&now!=3){
    s.append("cmd connectivity set-package-networking-enabled ").append(now!=3).append(" ").append(pkg).append("\n");
    s.append("cmd connectivity get-package-networking-enabled ").append(pkg).append(" | grep -q '").append(now==3?":deny":":allow").append("'\n");
   }
  }root(s.toString());
 }
 static int update(Context c,String pkg,int uid,int desired)throws Exception{
  synchronized(LOCK){
   if(!eligible(c,pkg,uid))throw new IllegalArgumentException("系统或共享 UID 暂不支持");
   if(desired< -1||desired>3)throw new IllegalArgumentException("invalid mask");
   Map<String,Integer> old=load(c);String k=key(pkg,uid);int current=old.getOrDefault(k,0);
   if(desired==-1)return current;
   Map<String,Integer> next=new TreeMap<>(old);next.put(k,desired);
   try{apply(old,next,false);if(!prefs(c).edit().putInt(k,desired).commit())throw new IOException("规则保存失败");}
   catch(Exception ex){try{apply(next,old,true);}catch(Exception rollback){android.util.Log.e("HyperNetControl","rollback failed",rollback);}throw ex;}
   return desired;
  }
 }
 static void restore(Context c)throws Exception{synchronized(LOCK){Map<String,Integer> r=load(c);apply(Collections.emptyMap(),r,true);}}
 @Override public Bundle call(String method,String arg,Bundle b){
  Bundle out=new Bundle();
  try{
   Context c=getContext();if(b==null)throw new IllegalArgumentException("invalid request");
   int caller=Binder.getCallingUid();String[] pkgs=c.getPackageManager().getPackagesForUid(caller);
   if(pkgs==null||!Arrays.asList(pkgs).contains("com.miui.securitycenter"))throw new SecurityException("caller denied");
   String t=b.getString("token");int uid=b.getInt("uid",-1);
   long identity=Binder.clearCallingIdentity();
   try{
    if(!eligible(c,arg,uid))throw new SecurityException("invalid app");
    Request r;
    synchronized(REQUESTS){
     r=REQUESTS.get(t);
     if(r==null||r.expires<SystemClock.elapsedRealtime()||r.done||r.uid!=uid||!r.pkg.equals(arg))throw new SecurityException("invalid migration request");
     if("claim".equals(method)){if(r.claimed)throw new SecurityException("already claimed");r.claimed=true;out.putBoolean("ok",true);return out;}
     if(!r.claimed)throw new SecurityException("unclaimed request");
    }
    if("rules".equals(method))out.putInt("mask",update(c,arg,uid,b.getInt("desired",-1)));
    else if("finish".equals(method)){
     String error=b.getString("migration_error");
     if(error==null&&!ownership(c).edit().putBoolean(key(arg,uid),true).commit())error="接管状态保存失败";
     synchronized(REQUESTS){r.error=error;r.done=true;}
     out.putBoolean("ok",error==null);
    }else throw new IllegalArgumentException("invalid request");
   }finally{Binder.restoreCallingIdentity(identity);}
  }catch(Exception e){out.putString("error",e.toString());}
  return out;
 }
 @Override public boolean onCreate(){return true;}
 @Override public Cursor query(Uri u,String[] p,String s,String[] a,String sort){return null;}
 @Override public String getType(Uri u){return null;}
 @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
 @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
