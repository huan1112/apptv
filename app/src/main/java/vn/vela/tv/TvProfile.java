package vn.vela.tv;

import android.app.ActivityManager;
import android.os.Build;
import java.util.Locale;

final class TvProfile {
    final boolean sony;
    final int targetMb;
    final String label;
    TvProfile(ActivityManager am){
        String model=Build.MODEL.toUpperCase(Locale.ROOT);
        sony=Build.MANUFACTURER.toUpperCase(Locale.ROOT).contains("SONY") || model.contains("BRAVIA") || model.contains("X85L");
        label=model.contains("X85L")?"Sony X85L":sony?"Sony BRAVIA":Build.MODEL;
        ActivityManager.MemoryInfo state=new ActivityManager.MemoryInfo();am.getMemoryInfo(state);
        int heap=am.getMemoryClass();
        int normal=Core.buffer(heap);
        if(state.lowMemory || am.isLowRamDevice())targetMb=12;
        // 4K HDR films reach 80 Mbps. 96 MiB holds about ten seconds of that. Only taken when the TV has room.
        else if(sony && state.availMem>=768L*1024*1024)targetMb=Math.min(96,Math.max(normal,am.getLargeMemoryClass()/4));
        else if(sony && state.availMem>=512L*1024*1024)targetMb=Math.min(64,Math.max(normal,heap/5));
        else targetMb=normal;
    }
}
