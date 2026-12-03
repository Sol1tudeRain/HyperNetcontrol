package local.hypernet.control;
import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.content.pm.*;
import android.net.ConnectivityManager;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

public final class Screen extends Activity {
 static final ExecutorService WORK=Executors.newSingleThreadExecutor();
 String target;int generation;boolean binding;int mask;ApplicationInfo app;
 LinearLayout body;TextView status,traffic;Switch wifi,mobile;
 @Override public void onCreate(Bundle state){
  int night=getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK;
  setTheme(night==android.content.res.Configuration.UI_MODE_NIGHT_YES?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
  super.onCreate(state);target=getIntent().getStringExtra("target");if(target==null)showList();else showDetail(target);
 }
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 TextView text(String s,int sp){TextView v=new TextView(this);v.setText(s);v.setTextSize(sp);v.setPadding(dp(20),dp(12),dp(20),dp(12));return v;}
 LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 void base(String title,boolean scrolling){
  body=column();LinearLayout root=column();LinearLayout bar=new LinearLayout(this);
  TextView back=text("‹",28);back.setContentDescription("返回");back.setOnClickListener(v->finish());bar.addView(back);TextView heading=text(title,22);bar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));root.addView(bar);
  if(scrolling){ScrollView s=new ScrollView(this);s.setFillViewport(true);s.addView(body);root.addView(s,new LinearLayout.LayoutParams(-1,0,1));}else root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
  setContentView(root);
 }
 void button(String label,Runnable action){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setOnClickListener(v->action.run());body.addView(b,new LinearLayout.LayoutParams(-1,-2));}
 void showList(){
  generation++;base("应用联网",false);
  button("授权 Root 与流量统计",()->{Toast.makeText(this,"正在请求授权",Toast.LENGTH_SHORT).show();WORK.execute(()->{String msg;try{rootSetup();msg="授权完成";}catch(Exception e){msg=e.toString();}final String m=msg;runOnUiThread(()->Toast.makeText(this,m,Toast.LENGTH_LONG).show());});});
  EditText search=new EditText(this);search.setSingleLine(true);search.setHint("搜索应用");search.setPadding(dp(20),dp(8),dp(20),dp(8));body.addView(search);
  ListView list=new ListView(this);body.addView(list,new LinearLayout.LayoutParams(-1,0,1));
  List<ApplicationInfo> all=new ArrayList<>(getPackageManager().getInstalledApplications(0));all.sort(Comparator.comparing(a->a.loadLabel(getPackageManager()).toString(),String.CASE_INSENSITIVE_ORDER));
  List<ApplicationInfo> shown=new ArrayList<>();ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,new ArrayList<>());list.setAdapter(adapter);
  Runnable refresh=()->{shown.clear();adapter.clear();String q=search.getText().toString().toLowerCase(Locale.ROOT);
   for(ApplicationInfo a:all){String label=a.loadLabel(getPackageManager()).toString();if((label+" "+a.packageName).toLowerCase(Locale.ROOT).contains(q)){shown.add(a);adapter.add(label+"\n"+a.packageName);}}adapter.notifyDataSetChanged();};
  search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){refresh.run();}public void afterTextChanged(Editable e){}});
  list.setOnItemClickListener((p,v,pos,id)->startActivity(new Intent(this,Screen.class).putExtra("target",shown.get(pos).packageName)));refresh.run();
 }
 void rootSetup()throws Exception{
  if(!"0".equals(Rules.root("id -u").trim()))throw new IOException("未获得 Root");
  Rules.root("cmd appops set local.hypernet.control GET_USAGE_STATS allow");
 }
 void showDetail(String pkg){
  int gen=++generation;base("网络使用情况",true);
  try{app=getPackageManager().getApplicationInfo(pkg,0);}catch(Exception e){body.addView(text("无法识别应用："+pkg,16));return;}
  LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(20),dp(12),dp(20),dp(12));
  ImageView icon=new ImageView(this);icon.setImageDrawable(app.loadIcon(getPackageManager()));header.addView(icon,new LinearLayout.LayoutParams(dp(48),dp(48)));header.addView(text(app.loadLabel(getPackageManager()).toString(),20));body.addView(header);
  wifi=new Switch(this);mobile=new Switch(this);wifi.setText("WLAN");mobile.setText("移动数据");
  for(Switch s:new Switch[]{wifi,mobile}){s.setPadding(dp(20),dp(18),dp(20),dp(18));s.setTextSize(16);s.setEnabled(false);body.addView(s,new LinearLayout.LayoutParams(-1,-2));}
  status=text("尚未接管",14);body.addView(status);
  traffic=text("本月流量\nWLAN：读取中\n移动数据：读取中",16);body.addView(traffic);
  button("授权 / 重试接管",()->init(gen));
  CompoundButton.OnCheckedChangeListener change=(v,on)->{if(binding)return;int bit=v==wifi?1:2,desired=on?mask&~bit:mask|bit;wifi.setEnabled(false);mobile.setEnabled(false);
   WORK.execute(()->{try{if(!Rules.owns(this,pkg,app.uid))throw new IOException("未接管");int m=Rules.update(this,pkg,app.uid,desired);post(gen,()->{mask=m;render();status.setText("由 HyperNetControl 管理");});}catch(Exception e){post(gen,()->{render();status.setText("操作失败："+e.getMessage());});}});};
  wifi.setOnCheckedChangeListener(change);mobile.setOnCheckedChangeListener(change);
  init(gen);
 }
 void post(int gen,Runnable r){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()&&generation==gen)r.run();});}
 void render(){binding=true;wifi.setChecked((mask&1)==0);mobile.setChecked((mask&2)==0);binding=false;wifi.setEnabled(true);mobile.setEnabled(true);}
 void init(int gen){
  wifi.setEnabled(false);mobile.setEnabled(false);status.setText("正在检查权限与接管状态…");
  final ApplicationInfo a=app;
  WORK.execute(()->{
   try{
    if(!Rules.eligible(this,a.packageName,a.uid))throw new IOException("系统或共享 UID 暂不支持");
    rootSetup();
    String token=Rules.request(a.packageName,a.uid);
    try{
     Intent i=new Intent("local.hypernet.control.MIGRATE").setPackage("com.miui.securitycenter").putExtra("pkg",a.packageName).putExtra("uid",a.uid).putExtra("token",token);
     sendBroadcast(i);
     long deadline=SystemClock.elapsedRealtime()+35000;
     while(SystemClock.elapsedRealtime()<deadline){
      Rules.Request r=Rules.status(token);
      boolean done;String error;synchronized(Rules.REQUESTS){done=r!=null&&r.done;error=r==null?"请求失效":r.error;}
      if(done){if(error!=null)throw new IOException(error);break;}
      Thread.sleep(150);
     }
     Rules.Request r=Rules.status(token);
     synchronized(Rules.REQUESTS){if(r==null||!r.done)throw new IOException("手机管家接管桥未响应，请打开一次手机管家后重试");if(r.error!=null)throw new IOException(r.error);}
    }finally{Rules.forget(token);}
    int m=Rules.update(this,a.packageName,a.uid,-1);
    post(gen,()->{mask=m;render();status.setText("由 HyperNetControl 管理");});
   }catch(Exception e){post(gen,()->status.setText("未接管："+e.getMessage()));}
   Calendar cal=Calendar.getInstance();cal.set(Calendar.DAY_OF_MONTH,1);cal.set(Calendar.HOUR_OF_DAY,0);cal.set(Calendar.MINUTE,0);cal.set(Calendar.SECOND,0);cal.set(Calendar.MILLISECOND,0);
   String w=stats(a.uid,ConnectivityManager.TYPE_WIFI,cal.getTimeInMillis()),m=stats(a.uid,ConnectivityManager.TYPE_MOBILE,cal.getTimeInMillis());
   post(gen,()->traffic.setText("本月流量\nWLAN："+w+"\n移动数据："+m));
  });
 }
 String stats(int uid,int type,long start){try{
  NetworkStatsManager n=getSystemService(NetworkStatsManager.class);long total=0;android.app.usage.NetworkStats s=n.queryDetailsForUid(type,null,start,System.currentTimeMillis(),uid);
  try{android.app.usage.NetworkStats.Bucket b=new android.app.usage.NetworkStats.Bucket();while(s.hasNextBucket())if(s.getNextBucket(b))total+=b.getRxBytes()+b.getTxBytes();}finally{s.close();}
  return android.text.format.Formatter.formatFileSize(this,total);
 }catch(Throwable t){return "暂不可读取";}}
}
