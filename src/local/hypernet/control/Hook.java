package local.hypernet.control;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import de.robv.android.xposed.*;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class Hook implements IXposedHookLoadPackage {
 static final String SC="com.miui.securitycenter", SETTINGS="com.android.settings", MOD="local.hypernet.control", P="com.miui.networkassistant.";
 static final String MIGRATE=MOD+".MIGRATE", DETAIL="miui.intent.action.NETWORKASSISTANT_APP_DETAIL", UNIVERSAL="miui.intent.action.NETWORKASSISTANT_UNIVERSAL_FRAGMENT_ACTIVITY", DETAIL_FRAGMENT=P+"ui.fragment.ShowAppDetailFragment", UNIVERSAL_CLASS=P+"ui.base.UniversalFragmentActivity";
 static final Uri URI=Uri.parse("content://local.hypernet.control.rules");
 static final ExecutorService WORK=Executors.newSingleThreadExecutor();
 static ClassLoader loader;static volatile boolean guarded,registered;
 static void log(String s){XposedBridge.log("[HyperNetControl] "+s);}
 static Context context(){try{return (Context)XposedHelpers.callStaticMethod(Class.forName("android.app.ActivityThread"),"currentApplication");}catch(Throwable t){return null;}}
 static File marker(Context c,String p,int uid){return new File(c.createDeviceProtectedStorageContext().getFilesDir(),"hnc_owned_v21/"+uid+"_"+p);}
 static boolean owned(Context c,String p,int uid){
  if(p==null||!p.matches("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)*")||!marker(c,p,uid).isFile())return false;
  try{c.getPackageManager().getApplicationInfo(MOD,0);ApplicationInfo a=c.getPackageManager().getApplicationInfo(p,0);return a.uid==uid&&eligible(c,a);}catch(Exception e){return false;}
 }
 static boolean eligible(Context c,ApplicationInfo a){if(a==null||a.uid<10000||a.uid>19999||SC.equals(a.packageName)||MOD.equals(a.packageName))return false;String[] x=c.getPackageManager().getPackagesForUid(a.uid);return x!=null&&x.length==1&&a.packageName.equals(x[0]);}
 // MIUI PackageUtil formats cloned/profile apps as package&#UID or package&@UID.
 static final class Target {
  final String pkg;final int uid;
  Target(String p,int u){pkg=p;uid=u;}
 }
 static Target parseTarget(Context c,Object raw){
  if(raw instanceof ApplicationInfo){ApplicationInfo a=(ApplicationInfo)raw;return new Target(a.packageName,a.uid);}
  if(!(raw instanceof String))return null;
  String value=(String)raw;
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("^([A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)*)(?:&[#@]([0-9]+))?$").matcher(value);
  if(!m.matches())return null;
  String pkg=m.group(1);int uid=-1;
  if(m.group(2)!=null){try{uid=Integer.parseInt(m.group(2));if(uid<=0)return null;}catch(NumberFormatException e){return null;}}
  else try{uid=c.getPackageManager().getApplicationInfo(pkg,0).uid;}catch(Exception e){return null;}
  return new Target(pkg,uid);
 }
 static Target target(Context c,Bundle b,int depth){
  if(b==null||depth>4)return null;
  for(String k:new String[]{"package_name","port.target.package","miui.intent.extra.PACKAGE_NAME","android.intent.extra.PACKAGE_NAME","package_name_arg","packageName","pkg","package",":settings:fragment_args_key"}){
   Target t=parseTarget(c,b.get(k));if(t!=null)return t;
  }
  for(String k:b.keySet()){Object o=b.get(k);if(o instanceof Bundle){Target t=target(c,(Bundle)o,depth+1);if(t!=null)return t;}if(o instanceof ApplicationInfo)return parseTarget(c,o);}
  return null;
 }
 static Intent detailIntent(Target t){
  return new Intent().setClassName(MOD,MOD+".Screen").putExtra("target",t.pkg).putExtra("target_uid",t.uid);
 }
 static Intent route(Context c,Intent i){
  if(i==null)return null;
  ComponentName cn=i.getComponent();String pkg=cn!=null?cn.getPackageName():i.getPackage(),cl=cn==null?"":cn.getClassName(),act=i.getAction();
  if(pkg!=null&&!SC.equals(pkg))return null;
  boolean universal=UNIVERSAL.equals(act)||UNIVERSAL_CLASS.equals(cl);
  boolean detail=DETAIL.equals(act)||cl.equals(P+"ui.activity.AppDetailActivity")||cl.equals(P+"ui.activity.ShowAppDetailActivity")
    ||universal&&DETAIL_FRAGMENT.equals(i.getStringExtra("fragment_name"));
  boolean list="miui.intent.action.NETWORKASSISTANT_FIREWALL".equals(act)||"miui.intent.action.SET_FIREWALL".equals(act)||cl.equals(P+"ui.activity.FirewallActivity");
  if(!detail&&!list){if(universal)log("universal unhandled fragment="+i.getStringExtra("fragment_name"));return null;}
  if(detail){
   Target p=target(c,i.getBundleExtra("fragment_arg"),0);if(p==null)p=target(c,i.getExtras(),0);
   if(p==null&&i.getData()!=null&&"package".equals(i.getData().getScheme()))p=parseTarget(c,i.getData().getSchemeSpecificPart());
   if(p==null){log("detail target missing: "+act+" "+cl+" keys="+(i.getExtras()==null?"none":i.getExtras().keySet())+" package_name="+(i.getExtras()==null?"none":String.valueOf(i.getExtras().get("package_name"))));return null;}
   log("redirect detail "+p.pkg+" uid="+p.uid);return detailIntent(p);
  }
  log("redirect firewall list");return new Intent().setClassName(MOD,MOD+".Screen");
 }
 static void installRouting(){
  XC_MethodHook routeHook=new XC_MethodHook(){@Override protected void beforeHookedMethod(MethodHookParam p){try{
   Context c=null;for(Object a:p.args)if(a instanceof Context){c=(Context)a;break;}if(c==null)c=context();if(c==null)return;
   for(int n=0;n<p.args.length;n++)if(p.args[n] instanceof Intent){Intent orig=(Intent)p.args[n],r=route(c,orig);if(r!=null){
    r.setFlags(orig.getFlags()&(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));
    p.args[n]=r;
   }}
  }catch(Throwable t){XposedBridge.log(t);}}};
  XposedBridge.hookAllMethods(Instrumentation.class,"execStartActivity",routeHook);
  XposedBridge.hookAllMethods(Instrumentation.class,"execStartActivityAsCaller",routeHook);
  XposedBridge.hookAllMethods(Instrumentation.class,"execStartActivities",new XC_MethodHook(){@Override protected void beforeHookedMethod(MethodHookParam p){try{
   Context c=null;for(Object a:p.args)if(a instanceof Context){c=(Context)a;break;}if(c==null)c=context();if(c==null)return;
   for(int j=0;j<p.args.length;j++)if(p.args[j] instanceof Intent[]){Intent[] intents=((Intent[])p.args[j]).clone();for(int n=0;n<intents.length;n++){Intent r=route(c,intents[n]);if(r!=null){r.setFlags(intents[n].getFlags()&(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));intents[n]=r;}}p.args[j]=intents;}
  }catch(Throwable t){XposedBridge.log(t);}}});
 
  log("settings/activity routing installed");
 }
 @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam l)throws Throwable{
  if(SETTINGS.equals(l.packageName)){installRouting();return;}
  if(!SC.equals(l.packageName))return;loader=l.classLoader;installRouting();
  // Direct native detail launch methods identified in the installed SecurityCenter DEX.
  try{
   Class<?> f=Class.forName(DETAIL_FRAGMENT,false,loader);
   XC_MethodHook h=new XC_MethodHook(){@Override protected void beforeHookedMethod(MethodHookParam p){try{
    Activity activity=(Activity)p.args[0];Target t=parseTarget(activity,p.args[1]);if(t==null)return;
    activity.startActivity(detailIntent(t));p.setResult(null);log("native detail redirect "+t.pkg+" uid="+t.uid);
   }catch(Throwable e){XposedBridge.log(e);}}};
   XposedHelpers.findAndHookMethod(f,"startAppDetailFragment",Activity.class,String.class,h);
   XposedHelpers.findAndHookMethod(f,"startAppDetailFragment",Activity.class,String.class,int.class,int.class,h);
  }catch(Throwable e){XposedBridge.log(e);}

  XposedBridge.hookAllMethods(Instrumentation.class,"callActivityOnCreate",new XC_MethodHook(){
   @Override protected void afterHookedMethod(MethodHookParam p){try{
    if(p.hasThrowable()||p.args.length==0||!(p.args[0] instanceof Activity))return;
    Activity a=(Activity)p.args[0];if(a.isFinishing())return;
    Intent original=new Intent(a.getIntent()).setComponent(a.getComponentName());
    Intent r=route(a,original);if(r==null)return;
    a.startActivity(r);a.finish();a.overridePendingTransition(0,0);log("receiver-side redirect "+a.getClass().getName());
   }catch(Throwable t){XposedBridge.log(t);}}
  });
  try{
   Class<?> sm=Class.forName("miui.security.SecurityManager",false,loader);
   XposedHelpers.findAndHookMethod(sm,"setMiuiFirewallRule",String.class,int.class,int.class,int.class,new XC_MethodHook(){
    @Override protected void beforeHookedMethod(MethodHookParam p){try{Context c=context();String pkg=(String)p.args[0];int uid=(Integer)p.args[1],type=(Integer)p.args[3];
     if(c!=null&&(type==0||type==1)&&owned(c,pkg,uid))p.args[2]=0;
    }catch(Throwable t){XposedBridge.log(t);}}
   });guarded=true;log("vendor guard installed");
  }catch(Throwable t){XposedBridge.log(t);}
  try{
   Class<?> work=Class.forName(P+"firewall.impl.MiuiNetdFirewall$WorkHandler",false,loader);
   Class<?> sm=Class.forName("miui.security.SecurityManager",false,loader);
   XposedHelpers.findAndHookMethod(work,"trySetMiuiFirewallRule",sm,String.class,int.class,int.class,int.class,new XC_MethodHook(){
    @Override protected void beforeHookedMethod(MethodHookParam p){try{Context c=context();int type=(Integer)p.args[4];if(c!=null&&(type==0||type==1)&&owned(c,(String)p.args[1],(Integer)p.args[2]))p.args[3]=0;}catch(Throwable t){XposedBridge.log(t);}}
   });guarded=true;
  }catch(Throwable t){XposedBridge.log(t);}
  if(!guarded)return;
  XposedHelpers.findAndHookMethod(Application.class,"attach",Context.class,new XC_MethodHook(){@Override protected void afterHookedMethod(MethodHookParam p){try{
   if(registered||!SC.equals(Application.getProcessName()))return;Context c=(Context)p.thisObject;
   BroadcastReceiver receiver=new BroadcastReceiver(){@Override public void onReceive(Context ctx,Intent i){
    if(!MIGRATE.equals(i.getAction()))return;String pkg=i.getStringExtra("pkg"),token=i.getStringExtra("token");int uid=i.getIntExtra("uid",-1);
    if(pkg==null||token==null)return;PendingResult pr=goAsync();
    WORK.execute(()->{boolean claimed=false;String err=null;try{
     ApplicationInfo a=c.getPackageManager().getApplicationInfo(pkg,0);if(a.uid!=uid||!eligible(c,a))return;
     Bundle claim=rpc(c,"claim",pkg,uid,token,-1,null);if(!claim.getBoolean("ok"))return;claimed=true;
     takeover(c,a,token);
    }catch(Throwable t){err=t.toString();XposedBridge.log(t);}finally{if(claimed)try{rpc(c,"finish",pkg,uid,token,-1,err);}catch(Throwable t){XposedBridge.log(t);}pr.finish();}
    });
   }};
   if(Build.VERSION.SDK_INT>=33)c.registerReceiver(receiver,new IntentFilter(MIGRATE),Context.RECEIVER_EXPORTED);else c.registerReceiver(receiver,new IntentFilter(MIGRATE));
   registered=true;log("migration bridge ready "+Application.getProcessName());
  }catch(Throwable t){XposedBridge.log(t);}}});
 }
 static Bundle rpc(Context c,String method,String pkg,int uid,String token,int desired,String error)throws Exception{
  Bundle b=new Bundle();b.putInt("uid",uid);b.putInt("desired",desired);b.putString("token",token);b.putString("migration_error",error);
  Bundle r=c.getContentResolver().call(URI,method,pkg,b);
  if(r==null||r.getString("error")!=null)throw new IOException(r==null?"模块服务未连接":r.getString("error"));return r;
 }
 static int rule(Context c,ApplicationInfo a,int mask,String token)throws Exception{
  int m=rpc(c,"rules",a.packageName,a.uid,token,mask,null).getInt("mask",-1);if(m<0||m>3)throw new IOException("invalid response");return m;
 }
 static boolean restrict(Object r){if(r==null)return false;if(!(r instanceof Enum))throw new IllegalStateException("unknown vendor rule");return "Restrict".equals(((Enum<?>)r).name());}
 static int vendorMask(Context c,String pkg)throws Exception{
  CountDownLatch latch=new CountDownLatch(1);IBinder[] raw=new IBinder[1];
  ServiceConnection conn=new ServiceConnection(){public void onServiceConnected(ComponentName n,IBinder b){raw[0]=b;latch.countDown();}public void onServiceDisconnected(ComponentName n){}public void onNullBinding(ComponentName n){latch.countDown();}};
  Intent i=new Intent().setClassName(SC,P+"service.FirewallService");
  if(!c.bindService(i,conn,Context.BIND_AUTO_CREATE))throw new IOException("原生防火墙服务不可用");
  try{if(!latch.await(5,TimeUnit.SECONDS)||raw[0]==null)throw new IOException("原生防火墙连接超时");
   Object b=XposedHelpers.callStaticMethod(Class.forName(P+"service.IFirewallBinder$Stub",false,loader),"asInterface",raw[0]);
   int m=0;
   if(restrict(XposedHelpers.callMethod(b,"getWifiRule",pkg))||restrict(XposedHelpers.callMethod(b,"getTempWifiRule",pkg)))m|=1;
   for(int slot=0;slot<2;slot++)if(restrict(XposedHelpers.callMethod(b,"getMobileRule",pkg,slot))||restrict(XposedHelpers.callMethod(b,"getTempMobileRule",pkg,slot)))m|=2;
   return m;
  }finally{c.unbindService(conn);}
 }

 static synchronized void takeover(Context c,ApplicationInfo a,String token)throws Exception{
  if(!guarded)throw new IOException("原生防火墙 Hook 未就绪");
  int current=rule(c,a,-1,token);if(owned(c,a.packageName,a.uid))return;
  int old=vendorMask(c,a.packageName),desired=old|current;
  if(rule(c,a,desired,token)!=desired)throw new IOException("规则未确认");
  File f=marker(c,a.packageName,a.uid);boolean ok=false;
  try{
   if(!f.getParentFile().isDirectory()&&!f.getParentFile().mkdirs())throw new IOException("无法保存接管标记");
   if(!f.createNewFile())throw new IOException("无法创建接管标记");
   Object sm=c.getSystemService("security");if(sm==null)throw new IOException("security service missing");
   for(int type=0;type<=1;type++)if(!Boolean.TRUE.equals(XposedHelpers.callMethod(sm,"setMiuiFirewallRule",a.packageName,a.uid,0,type)))throw new IOException("原生规则清除失败 "+type);
   ok=true;log("owned "+a.packageName+" mask="+desired);
  }finally{if(!ok){f.delete();log("migration failed; retained restrictive module rule");}}
 }
}
