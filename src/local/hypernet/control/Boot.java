package local.hypernet.control;
import android.content.*;
public final class Boot extends BroadcastReceiver {
 @Override public void onReceive(Context c,Intent i){PendingResult p=goAsync();new Thread(()->{try{Rules.restore(c);}catch(Exception e){android.util.Log.e("HyperNetControl","restore failed",e);}finally{p.finish();}},"hnc-restore").start();}
}
