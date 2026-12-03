package local.hypernet.control;
import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.content.pm.*;
import android.net.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import de.robv.android.xposed.*;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class Hook implements IXposedHookLoadPackage {
 static final String SC="com.miui.securitycenter", P="com.miui.networkassistant.", DETAIL=P+"ui.fragment.ShowAppDetailFragment";
 static final Uri URI=Uri.parse("content://local.hypernet.control.rules");
 static final ExecutorService WORK=Executors.newSingleThreadExecutor();
 static final Map<Activity,View> OVERLAYS=new WeakHashMap<>();
 static ClassLoader loader;static volatile boolean guarded;
 static void log(String s){XposedBridge.log("[HyperNetControl] "+s);}
 static Context context(){try{return (Context)XposedHelpers.callStaticMethod(Class.forName("android.app.ActivityThread"),"currentApplication");}catch(Throwable t){return null;}}
 static boolean eligible(Context c,ApplicationInfo a){if(a==null||a.uid<10000||a.uid>19999||SC.equals(a.packageName)||"local.hypernet.control".equals(a.packageName))return false;String[] x=c.getPackageManager().getPackagesForUid(a.uid);return x!=null&&x.length==1&&a.packageName.equals(x[0]);}
 static File marker(Context c,String p,int uid){return new File(c.createDeviceProtectedStorageContext().getFilesDir(),"hnc_owned_v2/"+uid+"_"+p);}
 static boolean owned(Context c,String p,int uid){return p!=null&&p.matches("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)*")&&marker(c,p,uid).isFile();}
 @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam l)throws Throwable{
  if(!SC.equals(l.packageName))return;loader=l.classLoader;
  try {
   Class<?> sm=Class.forName("miui.security.SecurityManager",false,loader);
   XposedHelpers.findAndHookMethod(sm,"setMiuiFirewallRule",String.class,int.class,int.class,int.class,new XC_MethodHook(){
    @Override protected void beforeHookedMethod(MethodHookParam p){try{
     Context c=context();String pkg=(String)p.args[0];int uid=(Integer)p.args[1],type=(Integer)p.args[3];
     if(c!=null&&(type==0||type==1)&&owned(c,pkg,uid)){
      ApplicationInfo a=c.getPackageManager().getApplicationInfo(pkg,0);
      if(a.uid==uid&&eligible(c,a))p.args[2]=0;
     }
    }catch(Throwable t){XposedBridge.log(t);}}
   });guarded=true;log("vendor rule guard installed");
  }catch(Throwable t){XposedBridge.log(t);}
  try{
   Class<?> f=Class.forName(DETAIL,false,loader);
   Class<?> sup=f;while(sup!=null){try{sup.getDeclaredMethod("performResume");break;}catch(NoSuchMethodException e){sup=sup.getSuperclass();}}
   if(sup==null)throw new IllegalStateException("fragment lifecycle not found");
   XposedBridge.hookAllMethods(sup,"performResume",new XC_MethodHook(){
    @Override protected void afterHookedMethod(MethodHookParam p){if(!DETAIL.equals(p.thisObject.getClass().getName()))return;try{
     Activity a=(Activity)XposedHelpers.callMethod(p.thisObject,"getActivity");if(a==null)return;
     ApplicationInfo app=resolve(a,(Bundle)XposedHelpers.callMethod(p.thisObject,"getArguments"),0);
     if(app==null)app=resolve(a,a.getIntent().getExtras(),0);
     if(app==null)for(Field fld:p.thisObject.getClass().getDeclaredFields())if(!Modifier.isStatic(fld.getModifiers())&&(fld.getType().getName().endsWith(".AppInfo")||ApplicationInfo.class.isAssignableFrom(fld.getType()))){fld.setAccessible(true);app=named(a,fld.get(p.thisObject));if(app!=null)break;}
     if(app!=null)show(a,app);else log("detail target unresolved");
    }catch(Throwable t){XposedBridge.log(t);}}
   });
   XposedBridge.hookAllMethods(sup,"performDestroyView",new XC_MethodHook(){
    @Override protected void beforeHookedMethod(MethodHookParam p){if(!DETAIL.equals(p.thisObject.getClass().getName()))return;try{Activity a=(Activity)XposedHelpers.callMethod(p.thisObject,"getActivity");remove(a);}catch(Throwable t){XposedBridge.log(t);}}
   });
  }catch(Throwable t){XposedBridge.log(t);}
  try{Class<?> list=Class.forName(P+"ui.activity.FirewallActivity",false,loader);
   XposedHelpers.findAndHookMethod(list,"onCreate",Bundle.class,new XC_MethodHook(){@Override protected void afterHookedMethod(MethodHookParam p){if(!p.hasThrowable())try{showList((Activity)p.thisObject);}catch(Throwable t){XposedBridge.log(t);}}});
  }catch(Throwable t){XposedBridge.log(t);}
 }
 static ApplicationInfo named(Activity a,Object obj){try{
  if(obj instanceof ApplicationInfo)return (ApplicationInfo)obj;
  String pkg=obj instanceof CharSequence?obj.toString():String.valueOf(XposedHelpers.getObjectField(obj,"packageName"));
  return a.getPackageManager().getApplicationInfo(pkg,0);
 }catch(Throwable e){return null;}}
 static ApplicationInfo resolve(Activity a,Bundle b,int depth){if(b==null||depth>3)return null;
  for(String key:new String[]{"port.target.package","miui.intent.extra.PACKAGE_NAME","package_name","packageName","pkg","package"}){ApplicationInfo x=named(a,b.get(key));if(x!=null)return x;}
  for(String key:b.keySet()){Object v=b.get(key);if(v instanceof Bundle){ApplicationInfo x=resolve(a,(Bundle)v,depth+1);if(x!=null)return x;}else if(v instanceof ApplicationInfo||v!=null&&v.getClass().getName().endsWith(".AppInfo")){ApplicationInfo x=named(a,v);if(x!=null)return x;}}
  return null;
 }
 static int rule(Context c,ApplicationInfo a,int mask)throws Exception{
  Bundle b=new Bundle();b.putInt("uid",a.uid);b.putInt("desired",mask);Bundle r=c.getContentResolver().call(URI,"rules",a.packageName,b);
  if(r==null||r.getString("error")!=null)throw new IOException(r==null?"模块服务未连接":r.getString("error"));int m=r.getInt("mask",-1);if(m<0||m>3)throw new IOException("invalid response");return m;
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
 static int takeover(Context c,ApplicationInfo a)throws Exception{
  if(!guarded)throw new IOException("原生防火墙 Hook 未就绪");
  int current=rule(c,a,-1);if(owned(c,a.packageName,a.uid))return current;
  int old=vendorMask(c,a.packageName),desired=old|current;
  // Apply and confirm our rules before allowing any vendor rule to be cleared.
  if(rule(c,a,desired)!=desired)throw new IOException("规则未确认");
  File f=marker(c,a.packageName,a.uid);boolean ok=false;
  try{
   if(!f.getParentFile().isDirectory()&&!f.getParentFile().mkdirs())throw new IOException("无法保存接管标记");
   if(!f.createNewFile())throw new IOException("无法创建接管标记");
   Object sm=c.getSystemService("security");if(sm==null)throw new IOException("security service missing");
   for(int type=0;type<=1;type++)if(!Boolean.TRUE.equals(XposedHelpers.callMethod(sm,"setMiuiFirewallRule",a.packageName,a.uid,0,type)))throw new IOException("原生规则清除失败 "+type);
   ok=true;log("owned "+a.packageName+" mask="+desired);return desired;
  }finally{if(!ok){f.delete();log("migration failed; retained restrictive module rule for safety");}}
 }
 static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
 static TextView text(Context c,String s,int sp){TextView v=new TextView(c);v.setText(s);v.setTextSize(sp);v.setPadding(dp(c,16),dp(c,12),dp(c,16),dp(c,12));return v;}
 static LinearLayout col(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
 static void remove(Activity a){if(a==null)return;View v=OVERLAYS.remove(a);if(v!=null&&v.getParent() instanceof ViewGroup)((ViewGroup)v.getParent()).removeView(v);}
 static void show(Activity a,ApplicationInfo app){
  if(OVERLAYS.containsKey(a))return;
  ViewGroup parent=a.findViewById(android.R.id.content);if(parent==null)return;
  ScrollView root=new ScrollView(a);android.util.TypedValue color=new android.util.TypedValue();
  a.getTheme().resolveAttribute(android.R.attr.colorBackground,color,true);root.setBackgroundColor(color.data);root.setClickable(true);root.setFillViewport(true);
  LinearLayout layout=col(a);root.addView(layout);parent.addView(root,new ViewGroup.LayoutParams(-1,-1));OVERLAYS.put(a,root);
  TextView title=text(a,"网络使用情况",24);layout.addView(title);layout.addView(text(a,app.loadLabel(a.getPackageManager())+"",18));
  Switch wifi=new Switch(a),mobile=new Switch(a);wifi.setText("WLAN");mobile.setText("移动数据");
  for(Switch s:new Switch[]{wifi,mobile}){s.setPadding(dp(a,16),dp(a,16),dp(a,16),dp(a,16));s.setEnabled(false);layout.addView(s,new LinearLayout.LayoutParams(-1,-2));}
  TextView status=text(a,"正在读取联网规则…",14);layout.addView(status);
  Calendar begin=Calendar.getInstance();begin.set(Calendar.DAY_OF_MONTH,1);begin.set(Calendar.HOUR_OF_DAY,0);begin.set(Calendar.MINUTE,0);begin.set(Calendar.SECOND,0);begin.set(Calendar.MILLISECOND,0);
  long start=begin.getTimeInMillis();TextView traffic=text(a,"本月流量\nWLAN：读取中\n移动数据：读取中",16);layout.addView(traffic);
  boolean supported=eligible(a,app);int[] mask={0};boolean[] binding={true};
  Runnable render=()->{binding[0]=true;wifi.setChecked((mask[0]&1)==0);mobile.setChecked((mask[0]&2)==0);binding[0]=false;wifi.setEnabled(supported);mobile.setEnabled(supported);};
  CompoundButton.OnCheckedChangeListener change=(v,on)->{if(binding[0])return;int bit=v==wifi?1:2,desired=on?(mask[0]&~bit):(mask[0]|bit);
   wifi.setEnabled(false);mobile.setEnabled(false);WORK.execute(()->{try{int n=rule(a,app,desired);a.runOnUiThread(()->{mask[0]=n;render.run();status.setText("由 HyperNetControl 管理");});}catch(Throwable e){a.runOnUiThread(()->{render.run();status.setText("操作失败："+e.getMessage());});}});};
  wifi.setOnCheckedChangeListener(change);mobile.setOnCheckedChangeListener(change);
  WORK.execute(()->{
   if(supported)try{int m=takeover(a,app);a.runOnUiThread(()->{mask[0]=m;render.run();status.setText("由 HyperNetControl 管理");});}catch(Throwable e){XposedBridge.log(e);a.runOnUiThread(()->status.setText("未接管："+e.getMessage()));}
   else a.runOnUiThread(()->status.setText("共享 UID 或系统 UID 暂不支持联网控制"));
   String w=stats(a,app.uid,ConnectivityManager.TYPE_WIFI,start),m=stats(a,app.uid,ConnectivityManager.TYPE_MOBILE,start);
   a.runOnUiThread(()->traffic.setText("本月流量\nWLAN："+w+"\n移动数据："+m));
  });log("detail "+app.packageName);
 }
 static String stats(Context c,int uid,int type,long start){
  try{NetworkStatsManager n=c.getSystemService(NetworkStatsManager.class);long total=0;android.app.usage.NetworkStats s=n.queryDetailsForUid(type,null,start,System.currentTimeMillis(),uid);
   try{android.app.usage.NetworkStats.Bucket b=new android.app.usage.NetworkStats.Bucket();while(s.hasNextBucket())if(s.getNextBucket(b))total+=b.getRxBytes()+b.getTxBytes();}finally{s.close();}
   return android.text.format.Formatter.formatFileSize(c,total);
  }catch(Throwable t){return "暂不可读取";}
 }
 static void showList(Activity a){
  LinearLayout root=col(a);EditText search=new EditText(a);search.setSingleLine(true);search.setHint("搜索应用");root.addView(search);ListView list=new ListView(a);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
  List<ApplicationInfo> all=new ArrayList<>(a.getPackageManager().getInstalledApplications(0));all.sort(Comparator.comparing(x->x.loadLabel(a.getPackageManager()).toString(),String.CASE_INSENSITIVE_ORDER));
  List<ApplicationInfo> shown=new ArrayList<>();ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_list_item_1,new ArrayList<>());list.setAdapter(adapter);
  Runnable refresh=()->{shown.clear();adapter.clear();String q=search.getText().toString().toLowerCase(Locale.ROOT);for(ApplicationInfo app:all){String label=app.loadLabel(a.getPackageManager()).toString();if((label+" "+app.packageName).toLowerCase(Locale.ROOT).contains(q)){shown.add(app);adapter.add(label+"\n"+app.packageName);}}adapter.notifyDataSetChanged();};
  search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){refresh.run();}public void afterTextChanged(Editable e){}});
  list.setOnItemClickListener((p,v,pos,id)->{try{ApplicationInfo app=shown.get(pos);Class<?> f=Class.forName(DETAIL,false,loader);XposedHelpers.callStaticMethod(f,"startAppDetailFragment",a,app.packageName);}catch(Throwable t){XposedBridge.log(t);Toast.makeText(a,"打开详情失败",Toast.LENGTH_SHORT).show();}});
  refresh.run();a.setContentView(root);a.setTitle("应用联网");log("list replacement installed");
 }
}
