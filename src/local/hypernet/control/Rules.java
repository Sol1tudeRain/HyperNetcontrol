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
 static SharedPreferences prefs(Context c){return c.createDeviceProtectedStorageContext().getSharedPreferences("rules",0);}
 static boolean eligible(Context c,String p,int uid){
  if(p==null||!p.matches("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)*")||uid<10000||uid>19999)return false;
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
   Context c=getContext();if(!"rules".equals(method)||b==null)throw new IllegalArgumentException("invalid request");
   int caller=Binder.getCallingUid();
   String[] pkgs=c.getPackageManager().getPackagesForUid(caller);
   if(caller!=android.os.Process.myUid()&&(pkgs==null||!Arrays.asList(pkgs).contains("com.miui.securitycenter")))throw new SecurityException("caller denied");
   long token=Binder.clearCallingIdentity();
   try{out.putInt("mask",update(c,arg,b.getInt("uid",-1),b.getInt("desired",-1)));}finally{Binder.restoreCallingIdentity(token);}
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
