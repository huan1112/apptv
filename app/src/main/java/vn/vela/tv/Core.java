package vn.vela.tv;
final class Core {
    static { System.loadLibrary("vela"); }
    static native String route(String address);
    static native boolean blocked(String host);
    static native int buffer(int memoryMB);
    static native String playlist(String data,String base);
    static native String sources(String id,int first);
    static native String folder(byte[] page,byte[] embed,byte[] sorted);
    static native boolean manifest(String url);
    static native String free(String list,String group,String only,boolean home);
    static native String shelf(String rows);
    static native String hayFrame(String url);
    static native String episodeExcept(String json,String slug,String part,int lang,int year,String failed);
    static native String episode(String json,String slug,String part,int lang,int year);
    static native String catalog(String titles);
    static native int stride(long held);
    static native int score(long ms,int height,int errors);
    static native int ahead(int base,long network,long bitrate,boolean seek,int mb);
    static native int window(long network,long bitrate,boolean steady);
}
