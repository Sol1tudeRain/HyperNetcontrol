package local.hypernet.control;
import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.content.pm.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.ConnectivityManager;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

public final class Screen extends Activity {
 static final ExecutorService WORK=Executors.newSingleThreadExecutor();
 static final Set<String> VERIFIED=new HashSet<>(); // accessed only by WORK
 static final int BLUE=0xff0d84ff;
 String target;int generation;boolean binding,ready,night;int mask,confirmed,revision;ApplicationInfo app;
 int bg,card,fg,muted,line,off;
 LinearLayout body;TextView wlanUsage,mobileUsage;CompoundButton wifi,mobile;Context nativeTheme;Class<?> nativeSwitch;
 @Override public void onCreate(Bundle state){
  night=(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
  setTheme(night?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
  super.onCreate(state);
  bg=night?0xff101010:0xfff5f5f5;card=night?0xff1c1c1e:0xffffffff;fg=night?0xfff4f4f4:0xff161616;muted=night?0xff99999f:0xff808087;line=night?0xff303034:0xffeeeeef;off=night?0xff454548:0xffd9d9dd;
  getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
  getWindow().getDecorView().setSystemUiVisibility(night?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  prepareNativeTheme();
  target=getIntent().getStringExtra("target");if(target==null)showList();else showDetail(target);
 }
 int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 TextView text(String s,int sp,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(sp);v.setTextColor(color);v.setIncludeFontPadding(false);return v;}
 LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 void ripple(View v){v.setBackground(new RippleDrawable(ColorStateList.valueOf(night?0x20ffffff:0x10000000),null,round(0xffffffff,12)));}
 void base(String title,boolean scrolling){
  body=column();body.setPadding(dp(16),0,dp(16),dp(24));
  LinearLayout root=column();root.setBackgroundColor(bg);
  LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(dp(8),0,dp(16),0);
  View back=new View(this){final Paint p=new Paint(3);@Override protected void onDraw(Canvas c){p.setColor(fg);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);float x=getWidth()/2f,y=getHeight()/2f;Path path=new Path();path.moveTo(x+dp(4),y-dp(8));path.lineTo(x-dp(4),y);path.lineTo(x+dp(4),y+dp(8));c.drawPath(path,p);}};
  back.setContentDescription("返回");back.setOnClickListener(v->finish());ripple(back);bar.addView(back,new LinearLayout.LayoutParams(dp(40),dp(48)));
  TextView heading=text(title,20,fg);heading.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);bar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));root.addView(bar,new LinearLayout.LayoutParams(-1,dp(56)));
  if(scrolling){ScrollView s=new ScrollView(this);s.setFillViewport(true);s.setVerticalScrollBarEnabled(false);s.addView(body);root.addView(s,new LinearLayout.LayoutParams(-1,0,1));}else root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
  setContentView(root);
 }
 void section(String s){TextView v=text(s,14,muted);v.setPadding(dp(14),dp(22),dp(14),dp(10));body.addView(v);}
 LinearLayout group(){LinearLayout v=column();v.setBackground(round(card,18));v.setClipToOutline(true);body.addView(v,new LinearLayout.LayoutParams(-1,-2));return v;}
 void divider(LinearLayout parent){View d=new View(this);d.setBackgroundColor(line);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(1));p.setMargins(dp(18),0,dp(18),0);parent.addView(d,p);}
 LinearLayout row(LinearLayout parent){LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(dp(18),0,dp(18),0);parent.addView(r,new LinearLayout.LayoutParams(-1,dp(64)));return r;}
 void prepareNativeTheme(){
  // Only installed trusted OEM system packages, never downloaded or third-party code.
  for(String pkg:new String[]{"com.android.settings","com.miui.securitycenter"})try{
   ApplicationInfo ai=getPackageManager().getApplicationInfo(pkg,0);
   if((ai.flags&ApplicationInfo.FLAG_SYSTEM)==0)continue;
   if(getPackageManager().checkSignatures("android",pkg)!=PackageManager.SIGNATURE_MATCH){
    String path=ai.sourceDir;
    if(path==null||!(path.startsWith("/system/")||path.startsWith("/system_ext/")||path.startsWith("/product/")||path.startsWith("/vendor/")))continue;
   }
   Context remote=createPackageContext(pkg,Context.CONTEXT_INCLUDE_CODE|Context.CONTEXT_IGNORE_SECURITY);
   Class<?> cls=Class.forName("miuix.slidingwidget.widget.SlidingButton",true,remote.getClassLoader());
   if(!CompoundButton.class.isAssignableFrom(cls))continue;
   int style=0;
   for(String n:new String[]{night?"Theme.Dark.Settings":"Theme.Light.Settings",night?"Theme.Dark":"Theme.Light","Theme.DayNight","Theme.AppCompat.DayNight"}){
    style=remote.getResources().getIdentifier(n,"style",pkg);if(style!=0)break;
   }
   if(style==0)style=ai.theme;if(style==0)continue;
   Context themed=new ContextThemeWrapper(remote,style);
   CompoundButton probe=(CompoundButton)cls.getConstructor(Context.class,android.util.AttributeSet.class).newInstance(themed,null);
   probe.measure(View.MeasureSpec.makeMeasureSpec(dp(120),View.MeasureSpec.AT_MOST),View.MeasureSpec.makeMeasureSpec(dp(64),View.MeasureSpec.AT_MOST));
   nativeTheme=themed;nativeSwitch=cls;
   android.util.Log.i("HyperNetControl","Native MIUIX widgets: "+pkg+" style="+style);
   return;
  }catch(Throwable e){android.util.Log.w("HyperNetControl","MIUIX unavailable: "+pkg,e);}
  android.util.Log.w("HyperNetControl","Using Android native switch fallback");
 }
 CompoundButton newSwitch(){
  if(nativeSwitch!=null)try{
   return (CompoundButton)nativeSwitch.getConstructor(Context.class,android.util.AttributeSet.class).newInstance(nativeTheme,null);
  }catch(Throwable e){android.util.Log.w("HyperNetControl","Native switch creation failed",e);}
  return new Switch(this);
 }
 void bindSwitch(CompoundButton b,CompoundButton.OnCheckedChangeListener l){
  b.setOnCheckedChangeListener(l);
  if(nativeSwitch!=null&&nativeSwitch.isInstance(b))try{
   nativeSwitch.getMethod("setOnPerformCheckedChangeListener",CompoundButton.OnCheckedChangeListener.class).invoke(b,l);
  }catch(Throwable e){android.util.Log.w("HyperNetControl","Native perform listener unavailable",e);}
 }
 CompoundButton switchRow(LinearLayout parent,String label){
  LinearLayout r=row(parent);TextView name=text(label,16,fg);r.addView(name,new LinearLayout.LayoutParams(0,-2,1));
  CompoundButton t=newSwitch();t.setContentDescription(label);t.setEnabled(false);
  r.addView(t,new LinearLayout.LayoutParams(-2,-2));
  r.setOnClickListener(v->{if(t.isEnabled())t.performClick();});return t;
 }
 TextView valueRow(LinearLayout parent,String label){LinearLayout r=row(parent);r.addView(text(label,16,fg),new LinearLayout.LayoutParams(0,-2,1));TextView val=text("—",15,muted);r.addView(val);return val;}
 void showList(){
  generation++;base("应用联网",false);
  EditText search=new EditText(this);search.setSingleLine(true);search.setTextSize(15);search.setTextColor(fg);search.setHintTextColor(muted);search.setHint("搜索应用");search.setBackground(round(card,16));search.setPadding(dp(16),0,dp(16),0);
  LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,dp(48));sp.setMargins(0,dp(8),0,dp(14));body.addView(search,sp);
  ListView list=new ListView(this);list.setDivider(null);list.setBackground(round(card,18));list.setClipToOutline(true);list.setVerticalScrollBarEnabled(false);body.addView(list,new LinearLayout.LayoutParams(-1,0,1));
  List<ApplicationInfo> all=new ArrayList<>(getPackageManager().getInstalledApplications(0));all.sort(Comparator.comparing(a->a.loadLabel(getPackageManager()).toString(),String.CASE_INSENSITIVE_ORDER));
  List<ApplicationInfo> shown=new ArrayList<>();
  BaseAdapter adapter=new BaseAdapter(){public int getCount(){return shown.size();}public Object getItem(int i){return shown.get(i);}public long getItemId(int i){return i;}
   public View getView(int i,View convert,android.view.ViewGroup parent){
    ApplicationInfo a=shown.get(i);LinearLayout r=new LinearLayout(Screen.this);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(dp(16),dp(12),dp(16),dp(12));r.setMinimumHeight(dp(64));
    ImageView image=new ImageView(Screen.this);image.setImageDrawable(a.loadIcon(getPackageManager()));r.addView(image,new LinearLayout.LayoutParams(dp(40),dp(40)));
    TextView label=text(a.loadLabel(getPackageManager()).toString(),16,fg);label.setPadding(dp(14),0,dp(12),0);label.setSingleLine(true);label.setEllipsize(TextUtils.TruncateAt.END);r.addView(label,new LinearLayout.LayoutParams(0,-2,1));r.addView(text("›",22,muted));return r;
   }};list.setAdapter(adapter);
  Runnable refresh=()->{shown.clear();String q=search.getText().toString().toLowerCase(Locale.ROOT);for(ApplicationInfo a:all){String label=a.loadLabel(getPackageManager()).toString();if((label+" "+a.packageName).toLowerCase(Locale.ROOT).contains(q))shown.add(a);}adapter.notifyDataSetChanged();};
  search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){refresh.run();}public void afterTextChanged(Editable e){}});
  list.setOnItemClickListener((p,v,pos,id)->startActivity(new Intent(this,Screen.class).putExtra("target",shown.get(pos).packageName)));refresh.run();
 }
  void rootSetup()throws Exception{
  if(!"0".equals(Rules.root("id -u").trim()))throw new IOException("未获得 Root");
  Rules.root("cmd appops set local.hypernet.control GET_USAGE_STATS allow");
 }

 void showDetail(String pkg){
  int gen=++generation;base("网络使用情况",true);
  try{app=getPackageManager().getApplicationInfo(pkg,0);}catch(Exception e){TextView info=text("当前用户中没有此应用，暂不支持独立管理。",16,muted);info.setPadding(dp(16),dp(24),dp(16),0);body.addView(info);return;}
  LinearLayout header=column();header.setGravity(Gravity.CENTER_HORIZONTAL);header.setPadding(0,dp(24),0,dp(12));
  ImageView icon=new ImageView(this);icon.setImageDrawable(app.loadIcon(getPackageManager()));header.addView(icon,new LinearLayout.LayoutParams(dp(64),dp(64)));
  TextView label=text(app.loadLabel(getPackageManager()).toString(),20,fg);label.setTypeface(Typeface.DEFAULT,Typeface.BOLD);label.setGravity(Gravity.CENTER);label.setPadding(0,dp(12),0,0);header.addView(label);body.addView(header);
  int requestedUid=getIntent().getIntExtra("target_uid",-1);
  if(requestedUid!=-1&&requestedUid!=app.uid||!Rules.eligible(this,pkg,app.uid)){
   section("联网控制");LinearLayout unsupported=group();
   TextView info=text(requestedUid!=-1&&requestedUid!=app.uid?"应用分身或其他用户暂不支持独立联网控制。":"此应用使用系统或共享 UID，暂不支持独立联网控制。",16,muted);
   info.setPadding(dp(18),dp(18),dp(18),dp(18));unsupported.addView(info);return;
  }
  section("联网控制");LinearLayout controls=group();wifi=switchRow(controls,"WLAN");divider(controls);mobile=switchRow(controls,"移动数据");
  section("本月流量使用情况");LinearLayout usage=group();wlanUsage=valueRow(usage,"WLAN");divider(usage);mobileUsage=valueRow(usage,"移动数据");
  if(Rules.owns(this,pkg,app.uid)) {mask=Rules.prefs(this).getInt(Rules.key(pkg,app.uid),0);confirmed=mask;render();}
  CompoundButton.OnCheckedChangeListener change=(v,on)->{
   if(binding||!ready)return;int bit=v==wifi?1:2;int desired=on?mask&~bit:mask|bit;
   if(desired==mask)return;mask=desired;int seq=++revision;
   // Optimistic UI: do not disable, rebuild or redraw either row on success.
   WORK.execute(()->{try{if(!Rules.owns(this,pkg,app.uid))throw new IOException("未接管");int m=Rules.update(this,pkg,app.uid,desired);
    post(gen,()->{confirmed=m;if(seq==revision&&mask!=m){mask=m;render();}});
   }catch(Exception e){post(gen,()->{if(seq==revision){mask=confirmed;render();}Toast.makeText(this,"操作失败："+e.getMessage(),Toast.LENGTH_LONG).show();});}});
  };
  bindSwitch(wifi,change);bindSwitch(mobile,change);init(gen);
 }
 void post(int gen,Runnable r){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()&&generation==gen)r.run();});}
 void render(){binding=true;boolean w=(mask&1)==0,m=(mask&2)==0;if(wifi.isChecked()!=w)wifi.setChecked(w);if(mobile.isChecked()!=m)mobile.setChecked(m);binding=false;}
 void init(int gen){
  final ApplicationInfo a=app;
  WORK.execute(()->{
   try{
    if(!Rules.eligible(this,a.packageName,a.uid))throw new IOException("系统或共享 UID 暂不支持");
    rootSetup();
    String key=Rules.key(a.packageName,a.uid);
    if(!Rules.owns(this,a.packageName,a.uid)||!VERIFIED.contains(key)){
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
    VERIFIED.add(key);
    }
    int m=Rules.update(this,a.packageName,a.uid,-1);

    post(gen,()->{confirmed=mask=m;render();ready=true;wifi.setEnabled(true);mobile.setEnabled(true);});
   }catch(Exception e){post(gen,()->Toast.makeText(this,"无法启用联网控制："+e.getMessage(),Toast.LENGTH_LONG).show());}
   Calendar cal=Calendar.getInstance();cal.set(Calendar.DAY_OF_MONTH,1);cal.set(Calendar.HOUR_OF_DAY,0);cal.set(Calendar.MINUTE,0);cal.set(Calendar.SECOND,0);cal.set(Calendar.MILLISECOND,0);
   String w=stats(a.uid,ConnectivityManager.TYPE_WIFI,cal.getTimeInMillis()),m=stats(a.uid,ConnectivityManager.TYPE_MOBILE,cal.getTimeInMillis());
   post(gen,()->{wlanUsage.setText(w);mobileUsage.setText(m);});
  });
 }
  String stats(int uid,int type,long start){try{
  NetworkStatsManager n=getSystemService(NetworkStatsManager.class);long total=0;android.app.usage.NetworkStats s=n.queryDetailsForUid(type,null,start,System.currentTimeMillis(),uid);
  try{android.app.usage.NetworkStats.Bucket b=new android.app.usage.NetworkStats.Bucket();while(s.hasNextBucket())if(s.getNextBucket(b))total+=b.getRxBytes()+b.getTxBytes();}finally{s.close();}
  return android.text.format.Formatter.formatFileSize(this,total);
 }catch(Throwable t){return "暂不可读取";}}
}

