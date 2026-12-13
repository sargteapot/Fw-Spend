package nz.co.fordwalls.fwspend;
import android.app.AlertDialog;
import android.widget.Toast;
import org.json.*;
import java.util.*;

final class QuickEntry {
    static final String KEY="quick_favourites";static final int LIMIT=24;
    final MainActivity a;
    QuickEntry(MainActivity a){this.a=a;}
    static class Template{
        final String place,what,category;final long cents;
        Template(String p,String w,String cat,long c){place=p;what=w;category=cat;cents=c;}
        String key(){return (place+"\u0000"+what+"\u0000"+category).toLowerCase(Locale.ROOT);}
        JSONObject json()throws Exception{return new JSONObject().put("place",place).put("what",what).put("category",category).put("cents",cents);}
        String label(MainActivity a){return place+(what.isEmpty()?"":" · "+what)+"\n"+a.amount(cents)+(category.isEmpty()?"":" · "+category);}
    }
    static String categoryFor(List<MainActivity.Entry> entries,String merchant){
        if(merchant==null||merchant.trim().isEmpty())return "";
        for(MainActivity.Entry e:entries)if(e.place.equalsIgnoreCase(merchant.trim())&&!e.category.isEmpty())return e.category;
        return "";
    }
    List<Template> favourites(){
        ArrayList<Template> out=new ArrayList<>();
        try{JSONArray ar=new JSONArray(a.prefs.getString(KEY,"[]"));for(int i=0;i<ar.length()&&i<LIMIT;i++){JSONObject o=ar.getJSONObject(i);long cents=o.getLong("cents");if(cents>0)out.add(new Template(o.getString("place"),o.getString("what"),o.getString("category"),cents));}}catch(Exception ignored){}
        return out;
    }
    void save(List<Template> list){try{JSONArray ar=new JSONArray();for(Template t:list)ar.put(t.json());a.prefs.edit().putString(KEY,ar.toString()).apply();}catch(Exception e){Toast.makeText(a,"Could not save favourites",Toast.LENGTH_LONG).show();}}
    void pin(Template t){
        List<Template> list=favourites();list.removeIf(x->x.key().equals(t.key()));list.add(0,t);if(list.size()>LIMIT)list.remove(list.size()-1);save(list);Toast.makeText(a,"Quick-entry favourite saved",Toast.LENGTH_SHORT).show();
    }
    void manage(){
        List<Template> list=favourites();if(list.isEmpty()){Toast.makeText(a,"Open a history entry to save a favourite",Toast.LENGTH_LONG).show();return;}
        String[] names=list.stream().map(t->t.label(a)).toArray(String[]::new);
        new AlertDialog.Builder(a).setTitle("Remove a favourite").setItems(names,(d,n)->{list.remove(n);save(list);}).setNegativeButton("Cancel",null).show();
    }
    void show(){
        List<Template> favourites=favourites(),list=new ArrayList<>(favourites);List<String> labels=new ArrayList<>();Set<String> keys=new HashSet<>();
        for(Template t:favourites){keys.add(t.key());labels.add("★ "+t.label(a));}
        int recent=0;for(MainActivity.Entry e:a.entries){if(recent>=12)break;Template t=new Template(e.place,e.what,e.category,e.cents);if(keys.add(t.key())){list.add(t);labels.add(t.label(a));recent++;}}
        if(list.isEmpty()){a.edit(null);return;}
        new AlertDialog.Builder(a).setTitle("Quick expenditure").setItems(labels.toArray(new String[0]),(d,n)->a.edit(null,null,list.get(n))).setNeutralButton("Manage favourites",(d,w)->manage()).setNegativeButton("Cancel",null).show();
    }
}
