package vn.vela.tv;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;
import org.json.*;

/** Pins, favourites, watch history, TV list and settings as one text file the phone can keep. */
final class Backup {
    static final String[] STORES={"pins","player","lineup","web.visits"};
    static final int MAX=400_000;
    static String encode(Map<String,Map<String,?>> stores)throws JSONException{
        JSONObject data=new JSONObject();
        for(String name:STORES){
            Map<String,?> values=stores.get(name);
            if(values==null)continue;
            JSONObject store=new JSONObject();
            for(Map.Entry<String,?> e:values.entrySet()){
                Object v=e.getValue();
                String type=v instanceof String?"s":v instanceof Boolean?"b":v instanceof Integer?"i":v instanceof Long?"l":
                    v instanceof Float?"f":v instanceof Set?"set":null;
                if(type==null)continue;
                store.put(e.getKey(),new JSONArray().put(type).put(v instanceof Set?new JSONArray((Set<?>)v):v));
            }
            data.put(name,store);
        }
        return new JSONObject().put("vela",1).put("data",data).toString();
    }
    /** Throws on anything that is not a Vela backup, before a single value is changed. */
    static Map<String,Map<String,Object>> decode(String text)throws JSONException{
        if(text==null||text.length()>MAX)throw new JSONException("size");
        JSONObject file=new JSONObject(text);
        if(file.getInt("vela")!=1)throw new JSONException("version");
        JSONObject data=file.getJSONObject("data");
        Map<String,Map<String,Object>> out=new LinkedHashMap<>();
        for(String name:STORES){
            if(!data.has(name))continue;
            JSONObject store=data.getJSONObject(name);
            Map<String,Object> values=new LinkedHashMap<>();
            for(Iterator<String> keys=store.keys();keys.hasNext();){
                String key=keys.next();
                JSONArray v=store.getJSONArray(key);
                String type=v.getString(0);
                Object value;
                switch(type){
                    case "s":value=v.getString(1);break;
                    case "b":value=v.getBoolean(1);break;
                    case "i":value=v.getInt(1);break;
                    case "l":value=v.getLong(1);break;
                    case "f":value=(float)v.getDouble(1);break;
                    case "set":
                        Set<String> set=new HashSet<>();JSONArray items=v.getJSONArray(1);
                        for(int i=0;i<items.length();i++)set.add(items.getString(i));
                        value=set;break;
                    default:throw new JSONException("type");
                }
                // A pin is opened straight away, so only web links are accepted back.
                if(name.equals("pins")&&!(value instanceof String&&((String)value).startsWith("https://")))throw new JSONException("pin");
                values.put(key,value);
            }
            out.put(name,values);
        }
        if(out.isEmpty())throw new JSONException("empty");
        return out;
    }
    static String save(Context c)throws JSONException{
        Map<String,Map<String,?>> all=new LinkedHashMap<>();
        for(String name:STORES)all.put(name,c.getSharedPreferences(name,0).getAll());
        return encode(all);
    }
    @SuppressWarnings("unchecked")
    static void restore(Context c,Map<String,Map<String,Object>> data){
        for(Map.Entry<String,Map<String,Object>> store:data.entrySet()){
            SharedPreferences.Editor e=c.getSharedPreferences(store.getKey(),0).edit().clear();
            for(Map.Entry<String,Object> item:store.getValue().entrySet()){
                String k=item.getKey();Object v=item.getValue();
                if(v instanceof String)e.putString(k,(String)v);
                else if(v instanceof Boolean)e.putBoolean(k,(Boolean)v);
                else if(v instanceof Integer)e.putInt(k,(Integer)v);
                else if(v instanceof Long)e.putLong(k,(Long)v);
                else if(v instanceof Float)e.putFloat(k,(Float)v);
                else e.putStringSet(k,(Set<String>)v);
            }
            e.apply();
        }
    }
}
