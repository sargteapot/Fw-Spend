package nz.co.fordwalls.fwspend;

import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.widget.Toast;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.Instant;
import java.math.BigDecimal;
import java.util.*;

final class SpendData {
    static final int BACKUP=201, RESTORE=202, CSV=203;
    static final int MAX=16*1024*1024, ROW_LIMIT=100000;
    static final String[] SPEND={"_id","cents","place","spent_at","category","what","fuel_source"};
    static final String[] PLANS={"_id","kind","name","cents","saved","due","repeat_mode","anchor","done"};
    final MainActivity a;
    SpendData(MainActivity a){this.a=a;}
    static boolean handles(int r){return r==BACKUP||r==RESTORE||r==CSV;}
    void show(){
        new AlertDialog.Builder(a).setTitle("Your data — files are not encrypted")
          .setItems(new String[]{"Create full backup","Restore full backup","Export spending CSV"},(d,n)->{int r=n==0?BACKUP:n==1?RESTORE:CSV;if(r==RESTORE)pick(r);else new AlertDialog.Builder(a).setTitle("Save to private storage").setMessage(r==BACKUP?"The backup contains all spending and plans. It is not encrypted.":"The CSV contains spending history and is not encrypted. It cannot be used to restore plans.").setNegativeButton("Cancel",null).setPositiveButton("Choose file",(x,w)->pick(r)).show();})
          .setNegativeButton("Cancel",null).show();
    }
    void pick(int r){
        Intent i=new Intent(r==RESTORE?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(r==RESTORE?"*/*":r==CSV?"text/csv":"application/json");
        if(r!=RESTORE)i.putExtra(Intent.EXTRA_TITLE,"FW-Spend-"+LocalDate.now()+(r==CSV?".csv":".json"));
        try{a.startActivityForResult(i,r);}catch(Exception ex){message("No file picker available");}
    }
    void message(String s){Toast.makeText(a,s,Toast.LENGTH_LONG).show();}
    void handle(int r,Uri uri){
        try{
            if(r==RESTORE){Snapshot s=readBackup(uri);confirm(s);}
            else{
                byte[] bytes=r==BACKUP?snapshot().toString().getBytes(StandardCharsets.UTF_8):csv();
                if(bytes.length>MAX)throw new IOException("Export exceeds size limit");
                try(OutputStream out=a.getContentResolver().openOutputStream(uri,"wt")){
                    if(out==null)throw new IOException("Cannot open output");out.write(bytes);out.flush();
                }
                message(r==BACKUP?"Backup saved":"Spending CSV saved");
            }
        }catch(Exception ex){message(r==RESTORE?"Backup could not be read or is invalid. Nothing changed.":"Export failed. Check the selected file.");}
    }
    JSONObject snapshot()throws Exception{
        SQLiteDatabase db=a.store.getReadableDatabase();db.beginTransaction();
        try{
            JSONObject result=new JSONObject().put("format","FW Spend").put("version",4).put("currency","NZD")
              .put("createdAt",Instant.now().toString()).put("spend",rows(db,"spend",SPEND)).put("plans",rows(db,"plans",PLANS)).put("fuelSeen",rows(db,"fuel_seen",new String[]{"source_id"})).put("limits",rows(db,"spend_limits",new String[]{"category","period","cents"}));
            db.setTransactionSuccessful();return result;
        }finally{db.endTransaction();}
    }
    static JSONArray rows(SQLiteDatabase db,String table,String[] columns)throws Exception{
        JSONArray arr=new JSONArray();
        try(Cursor c=db.query(table,columns,null,null,null,null,table.equals("fuel_seen")?"source_id ASC":table.equals("spend_limits")?"category ASC, period ASC":"_id ASC")){
            while(c.moveToNext()){
                if(arr.length()>=ROW_LIMIT)throw new IOException("Too many records");
                JSONObject row=new JSONObject();
                for(int i=0;i<columns.length;i++)row.put(columns[i],c.getType(i)==Cursor.FIELD_TYPE_INTEGER?(Object)c.getLong(i):c.getString(i));
                arr.put(row);
            }
        }
        return arr;
    }
    byte[] csv()throws Exception{
        StringBuilder b=new StringBuilder("Record ID,Amount NZD,Merchant,Date/time (UTC),Category,What,FW Fuel source ID\r\n");
        try(Cursor c=a.store.getReadableDatabase().query("spend",SPEND,null,null,null,null,"spent_at DESC, _id DESC")){
            while(c.moveToNext()){
                b.append(c.getLong(0)).append(',').append(BigDecimal.valueOf(c.getLong(1),2).toPlainString()).append(',')
                 .append(ExportText.cell(c.getString(2))).append(',').append(Instant.ofEpochMilli(c.getLong(3))).append(',')
                 .append(ExportText.cell(c.getString(4))).append(',').append(ExportText.cell(c.getString(5))).append(',').append(ExportText.cell(c.getString(6))).append("\r\n");
                if(b.length()>MAX)throw new IOException("Too many records");
            }
        }
        return b.toString().getBytes(StandardCharsets.UTF_8);
    }
    Snapshot readBackup(Uri uri)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(InputStream in=a.getContentResolver().openInputStream(uri)){
            if(in==null)throw new IOException("No input");byte[] buf=new byte[8192];int n;
            while((n=in.read(buf))!=-1){if(out.size()+n>MAX)throw new IOException("Backup too large");out.write(buf,0,n);}
        }
        JSONTokener tok=new JSONTokener(new String(out.toByteArray(),StandardCharsets.UTF_8));
        Object obj=tok.nextValue();if(!(obj instanceof JSONObject)||tok.nextClean()!=0)throw new IOException("Invalid JSON");
        return validate((JSONObject)obj);
    }
    static class Snapshot{
        final List<ContentValues> spend,plans,limits;final Set<String> seen;
        Snapshot(List<ContentValues>s,List<ContentValues>p,Set<String> ids,List<ContentValues> l){spend=s;plans=p;seen=ids;limits=l;}
    }
    static long number(JSONObject o,String key,long min,long max)throws Exception{
        Object v=o.get(key);
        if(!(v instanceof Integer)&&!(v instanceof Long))throw new IOException("Expected integer");
        long n=((Number)v).longValue();if(n<min||n>max)throw new IOException("Invalid integer");return n;
    }
    static String str(JSONObject o,String key,boolean required)throws Exception{
        Object v=o.get(key);if(!(v instanceof String))throw new IOException("Expected string");
        String s=(String)v;if((required&&s.trim().isEmpty())||s.length()>100000||s.indexOf(0)>=0)throw new IOException("Invalid text");return s;
    }
    static List<ContentValues> validatedRows(JSONArray arr,boolean plan,long version)throws Exception{
        if(arr.length()>ROW_LIMIT)throw new IOException("Too many records");
        List<ContentValues> list=new ArrayList<>();Set<Long> ids=new HashSet<>();
        for(int i=0;i<arr.length();i++){
            JSONObject row=arr.getJSONObject(i);ContentValues cv=new ContentValues();
            long id=number(row,"_id",1,Long.MAX_VALUE-1);if(!ids.add(id))throw new IOException("Duplicate ID");cv.put("_id",id);
            cv.put("cents",number(row,"cents",1,Long.MAX_VALUE));
            if(!plan){
                cv.put("place",str(row,"place",true));cv.put("category",str(row,"category",false));cv.put("what",version>=2?str(row,"what",false):"");String source=version>=3?str(row,"fuel_source",false):"";if(source.length()>100)throw new IOException("Invalid source ID");cv.put("fuel_source",source);
                cv.put("spent_at",number(row,"spent_at",Long.MIN_VALUE,Long.MAX_VALUE));
            }else{
                int kind=(int)number(row,"kind",0,2),repeat=(int)number(row,"repeat_mode",0,4);
                long saved=number(row,"saved",0,Long.MAX_VALUE);String due=str(row,"due",false);
                if(!due.isEmpty())LocalDate.parse(due);
                if((kind==2&&due.isEmpty())||(kind!=2&&repeat!=0)||(kind!=0&&saved!=0)||(kind==1&&!due.isEmpty()))throw new IOException("Invalid plan");
                cv.put("kind",kind);cv.put("name",str(row,"name",true));cv.put("saved",saved);cv.put("due",due);
                cv.put("repeat_mode",repeat);cv.put("anchor",number(row,"anchor",1,31));cv.put("done",number(row,"done",0,1));
            }
            list.add(cv);
        }
        return list;
    }
    static Snapshot validate(JSONObject obj)throws Exception{
        if(!"FW Spend".equals(obj.get("format"))||!"NZD".equals(obj.get("currency")))throw new IOException("Unsupported backup");
        long version=number(obj,"version",1,4);List<ContentValues> spends=validatedRows(obj.getJSONArray("spend"),false,version);Set<String> seen=new HashSet<>(),linked=new HashSet<>();
        if(version>=3){JSONArray ids=obj.getJSONArray("fuelSeen");if(ids.length()>ROW_LIMIT)throw new IOException("Too many source IDs");for(int i=0;i<ids.length();i++){String id=str(ids.getJSONObject(i),"source_id",true);if(id.length()>100||!seen.add(id))throw new IOException("Invalid source ID");}}
        for(ContentValues cv:spends){String id=cv.getAsString("fuel_source");if(!id.isEmpty()&&(!linked.add(id)||!seen.contains(id)))throw new IOException("Invalid linked fuel record");}
        List<ContentValues> limits=new ArrayList<>();Set<String> keys=new HashSet<>();
        if(version>=4){JSONArray ar=obj.getJSONArray("limits");if(ar.length()>500)throw new IOException("Too many limits");for(int i=0;i<ar.length();i++){JSONObject row=ar.getJSONObject(i);String cat=str(row,"category",true);if(cat.length()>200||!cat.equals(SpendLimits.key(cat)))throw new IOException("Invalid category");int period=(int)number(row,"period",0,1);if(!keys.add(cat+"\u0000"+period))throw new IOException("Duplicate limit");ContentValues cv=new ContentValues();cv.put("category",cat);cv.put("period",period);cv.put("cents",number(row,"cents",1,Long.MAX_VALUE));limits.add(cv);}}
        return new Snapshot(spends,validatedRows(obj.getJSONArray("plans"),true,version),seen,limits);
    }
    void confirm(Snapshot s){
        new AlertDialog.Builder(a).setTitle("Replace local spending and plans?")
          .setMessage("This backup contains "+s.spend.size()+" spending records and "+s.plans.size()+" plans. Restoring replaces ALL existing spending, goals, wishlist, bills and category limits. Create a backup first if you need the existing records. This does not merge. Fuel sync and bill reminders will be paused; enable them again after restoration.")
          .setNegativeButton("Cancel",null).setPositiveButton("Replace all",(d,w)->restore(s)).show();
    }
    void restore(Snapshot s){
        try{
            SQLiteDatabase db=a.store.getWritableDatabase();db.beginTransaction();
            try{
                a.prefs.edit().remove(FuelLink.SELECTION).commit();db.delete("spend",null,null);db.delete("plans",null,null);db.delete("fuel_seen",null,null);db.delete("spend_limits",null,null);
                for(ContentValues cv:s.spend)db.insertOrThrow("spend",null,cv);
                for(ContentValues cv:s.plans)db.insertOrThrow("plans",null,cv);for(String id:s.seen){ContentValues v=new ContentValues();v.put("source_id",id);db.insertOrThrow("fuel_seen",null,v);}
                for(ContentValues cv:s.limits)db.insertOrThrow("spend_limits",null,cv);
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
        }catch(Exception ex){message("Restore failed; existing records retained");return;}
        BillReminder.disable(a);a.refresh();message("Backup restored");
    }
}
