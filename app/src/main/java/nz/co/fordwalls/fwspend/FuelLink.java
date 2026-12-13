package nz.co.fordwalls.fwspend;

import android.app.AlertDialog;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.widget.Toast;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.json.*;

final class FuelLink {
    static final String SELECTION="fuel_vehicle_selection", PKG="nz.co.fordwalls.fwfuel", PIN="964e9bdd82892581f2fcb6b5e54a54e4b9764d199bb66205c58f4340a0d238c3";
    static final Uri VEHICLES=Uri.parse("content://nz.co.fordwalls.fwfuel.spend/vehicles/v1"),FILLS=Uri.parse("content://nz.co.fordwalls.fwfuel.spend/fills/v1");
    final MainActivity a;
    final java.util.concurrent.atomic.AtomicBoolean busy=new java.util.concurrent.atomic.AtomicBoolean();
    FuelLink(MainActivity a){this.a=a;}
    static void createTables(SQLiteDatabase db){
        db.execSQL("CREATE TABLE IF NOT EXISTS fuel_seen(source_id TEXT PRIMARY KEY NOT NULL)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS spend_fuel_source ON spend(fuel_source) WHERE fuel_source <> ''");
    }
    static class Vehicle{
        final String id,label;
        Vehicle(String id,String label){this.id=id;this.label=label;}
    }
    String raw(){return a.prefs.getString(SELECTION,"{}");}
    JSONObject selected(){try{return new JSONObject(raw());}catch(Exception e){return new JSONObject();}}
    String summary(){int n=selected().length();return n==0?"Fuel sync off · no vehicles selected":n+" selected vehicle(s) · sync on opening Spend";}
    void ui(Runnable r){a.runOnUiThread(()->{if(!a.isFinishing()&&!a.isDestroyed())r.run();});}
    void msg(String s){ui(()->Toast.makeText(a,s,Toast.LENGTH_LONG).show());}
    void verifyPeer()throws Exception{
        PackageManager pm=a.getPackageManager();PackageInfo p=pm.getPackageInfo(PKG,SpendUpdater.flags());
        if(!PIN.equals(SpendUpdater.cert(p)))throw new SecurityException("FW Fuel signing identity differs");
        ProviderInfo provider=pm.resolveContentProvider("nz.co.fordwalls.fwfuel.spend",0);
        if(provider==null||!PKG.equals(provider.packageName))throw new IllegalStateException("Update FW Fuel to enable its Spend connection");
    }
    List<Vehicle> vehicles()throws Exception{
        verifyPeer();List<Vehicle> list=new ArrayList<>();Set<String> ids=new HashSet<>();
        try(Cursor c=a.getContentResolver().query(VEHICLES,null,null,null,null)){
            if(c==null)throw new IllegalStateException("Fuel vehicle list unavailable");
            while(c.moveToNext()){String id=c.getString(0),name=c.getString(1),reg=c.getString(2),fleet=c.getString(3);if(id==null||id.isEmpty()||id.length()>100||!ids.add(id)||list.size()>=500)throw new IllegalStateException("Invalid vehicle list");
                list.add(new Vehicle(id,name+(reg.isEmpty()?"":" · "+reg)+(fleet.isEmpty()?"":" · Fleet "+fleet)));}
        }return list;
    }
    void choose(){
        if(!busy.compareAndSet(false,true)){msg("Fuel sync busy");return;}
        new Thread(()->{try{List<Vehicle> list=vehicles();ui(()->showSelection(list));}
            catch(Exception e){msg("FW Fuel connection unavailable. Install or update the signed FW Fuel app.");}finally{busy.set(false);}},"fuel-vehicles").start();
    }
    void showSelection(List<Vehicle> list){
        if(list.isEmpty()){new AlertDialog.Builder(a).setTitle("No FW Fuel vehicles").setMessage("Add a vehicle in FW Fuel first.").setPositiveButton("OK",null).show();return;}
        JSONObject old=selected();String[] labels=new String[list.size()];boolean[] checks=new boolean[list.size()];
        for(int i=0;i<list.size();i++){labels[i]=list.get(i).label;checks[i]=old.has(list.get(i).id);}
        new AlertDialog.Builder(a).setTitle("Personal fuel vehicles")
            .setMultiChoiceItems(labels,checks,(d,n,v)->checks[n]=v)
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Continue",(d,w)->{
                boolean any=false,newVehicle=false;for(int i=0;i<checks.length;i++)if(checks[i]){any=true;if(!old.has(list.get(i).id))newVehicle=true;}
                if(!any||!newVehicle){saveSelection(list,checks,old,false);return;}
                new AlertDialog.Builder(a).setTitle("Newly selected vehicles").setMessage("Only select vehicles whose fuel you personally pay for. Existing imported expenses remain in Spend if you deselect a vehicle.\n\nStart from now, or also import earlier paid fuel? Potential manual duplicates are skipped.")
                    .setNegativeButton("Cancel",null).setNeutralButton("Include history",(x,n)->saveSelection(list,checks,old,true)).setPositiveButton("New fills only",(x,n)->saveSelection(list,checks,old,false)).show();
            }).show();
    }
    void saveSelection(List<Vehicle> list,boolean[] checks,JSONObject old,boolean history){
        try{JSONObject next=new JSONObject();long now=System.currentTimeMillis();for(int i=0;i<checks.length;i++)if(checks[i]){String id=list.get(i).id;next.put(id,old.has(id)?old.getLong(id):history?0L:now);}
            a.prefs.edit().putString(SELECTION,next.toString()).apply();if(next.length()==0)msg("Fuel sync switched off; existing expenses kept");else sync(true);
        }catch(Exception e){msg("Could not save vehicle selection");}
    }
    static class Fill{
        String id,vehicle,kind,station;long time,cents,ml;
        Fill(Cursor c){id=c.getString(0);vehicle=c.getString(1);time=c.getLong(2);cents=c.getLong(3);kind=c.getString(4);ml=c.getLong(5);station=c.getString(6);}
    }
    List<Fill> fills(JSONObject selection)throws Exception{
        List<String> ids=new ArrayList<>();Iterator<String> it=selection.keys();while(it.hasNext())ids.add(it.next());if(ids.size()>500)throw new IllegalStateException("Too many vehicles");
        List<Fill> out=new ArrayList<>();Set<String> seen=new HashSet<>();
        try(Cursor c=a.getContentResolver().query(FILLS,null,null,ids.toArray(new String[0]),null)){
            if(c==null)throw new IllegalStateException("Fuel history unavailable");
            while(c.moveToNext()){Fill f=new Fill(c);if(f.id==null||f.id.isEmpty()||f.id.length()>100||!seen.add(f.id)||!selection.has(f.vehicle)||f.time<0||f.ml<=0||f.cents>100000000||out.size()>=100000)throw new IllegalStateException("Invalid fill");
                if(f.cents>0&&f.time>=selection.getLong(f.vehicle))out.add(f);}
        }return out;
    }
    void sync(boolean manual){
        final String raw=raw();final JSONObject selection=selected();if(selection.length()==0){if(manual)msg("Select personal vehicles first");return;}
        if(!busy.compareAndSet(false,true)){if(manual)msg("Fuel sync already running");return;}
        new Thread(()->{int added=0,possible=0;MainActivity.Store store=null;try{
            Map<String,String> names=new HashMap<>();for(Vehicle v:vehicles())names.put(v.id,v.label);
            List<Fill> fills=fills(selection);
            store=new MainActivity.Store(a.getApplicationContext());SQLiteDatabase db=store.getWritableDatabase();db.beginTransaction();
            try{
                if(!raw.equals(raw()))return;
                for(Fill f:fills){
                    if(!names.containsKey(f.vehicle))continue;
                    try(Cursor exists=db.rawQuery("SELECT 1 FROM fuel_seen WHERE source_id=?",new String[]{f.id})){if(exists.moveToFirst())continue;}
                    LocalDate day=Instant.ofEpochMilli(f.time).atZone(ZoneId.systemDefault()).toLocalDate();
                    long start=day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),end=day.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
                    try(Cursor dup=db.rawQuery("SELECT 1 FROM spend WHERE fuel_source='' AND cents=? AND spent_at>=? AND spent_at<? LIMIT 1",new String[]{Long.toString(f.cents),Long.toString(start),Long.toString(end)})){if(dup.moveToFirst()){possible++;continue;}}
                    ContentValues v=new ContentValues();v.put("cents",f.cents);v.put("place",f.station==null||f.station.trim().isEmpty()?"FW Fuel":f.station);v.put("spent_at",f.time);v.put("category","Fuel");v.put("what",f.kind+" · "+BigDecimal.valueOf(f.ml,3).stripTrailingZeros().toPlainString()+" L · "+names.get(f.vehicle));v.put("fuel_source",f.id);db.insertOrThrow("spend",null,v);
                    ContentValues marker=new ContentValues();marker.put("source_id",f.id);db.insertOrThrow("fuel_seen",null,marker);added++;
                }db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            final int imported=added,duplicates=possible;ui(()->{if(imported>0)a.refresh();if(manual||imported>0)Toast.makeText(a,imported+" fuel expense(s) added"+(duplicates>0?" · "+duplicates+" possible manual duplicate(s) skipped":""),Toast.LENGTH_LONG).show();});
        }catch(Exception e){if(manual)msg("Fuel sync failed. Check that FW Fuel is updated.");}finally{if(store!=null)store.close();busy.set(false);}},"spend-fuel-sync").start();
    }
}
