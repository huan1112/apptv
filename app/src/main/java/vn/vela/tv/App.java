package vn.vela.tv;

import android.app.Application;

/** Writes a crash down before Android closes the app, for the "Báo lỗi" screen. */
public final class App extends Application {
    @Override public void onCreate(){
        super.onCreate();
        Thread.UncaughtExceptionHandler system=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{
            try{ErrorLog.add(this,"Ứng dụng bị văng",ErrorLog.trace(error));}catch(Throwable ignored){}
            if(system!=null)system.uncaughtException(thread,error);
        });
    }
}
