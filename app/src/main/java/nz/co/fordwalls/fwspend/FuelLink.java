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
        String id,vehicle,kind,station,basis;long time,cents,ml;
        Fill(Cursor c){id=c.getString(0);vehicle=c.getString(1);time=c.getLong(2);cents=c.getLong(3);kind=c.getString(4);ml=c.getLong(5);station=c.getString(6);
            int column=c.getColumnIndex("actual_override");
            basis=column<0?"Payment basis unavailable":c.getInt(column)==1?"Actual paid":"Calculated payment";}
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
    static final String CANDIDATES="SELECT _id,cents,place,spent_at,category FROM spend WHERE fuel_source='' AND lower(trim(category)) IN ('fuel','') AND cents=? AND spent_at>=? AND spent_at<? ORDER BY spent_at,_id";
    static final String LINKED="SELECT _id,cents,place,spent_at,category FROM spend WHERE fuel_source=? AND fuel_source<>''";
    static final String UNCHANGED="_id=? AND cents=? AND place=? AND spent_at=? AND category=? AND fuel_source=?";
    static final class Review {
        final Fill fill;
        final String name,place,category;
        final long row,cents,time;
        final boolean linked;
        Review(Fill fill,String name,Cursor c,boolean linked){
            this.fill=fill;this.name=name;this.linked=linked;
            row=c.getLong(0);cents=c.getLong(1);place=c.getString(2);time=c.getLong(3);category=c.getString(4);
        }
        String[] snapshot(){return new String[]{Long.toString(row),Long.toString(cents),place,Long.toString(time),category,linked?fill.id:""};}
    }
    static void add(SQLiteDatabase db,Fill f,String name){
        ContentValues v=new ContentValues();v.put("cents",f.cents);v.put("place",f.station==null||f.station.trim().isEmpty()?"FW Fuel":f.station);v.put("spent_at",f.time);v.put("category","Fuel");v.put("what",f.kind+" · "+BigDecimal.valueOf(f.ml,3).stripTrailingZeros().toPlainString()+" L · "+name+" · "+f.basis);v.put("fuel_source",f.id);db.insertOrThrow("spend",null,v);
        ContentValues marker=new ContentValues();marker.put("source_id",f.id);db.insertOrThrow("fuel_seen",null,marker);
    }
    static boolean seen(SQLiteDatabase db,String id){
        try(Cursor c=db.rawQuery("SELECT 1 FROM fuel_seen WHERE source_id=?",new String[]{id})){return c.moveToFirst();}
    }
    static String day(long time){return Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate().toString();}
    void review(List<Review> pending,String selection){
        String[] labels=new String[pending.size()];
        for(int i=0;i<labels.length;i++){
            Review item=pending.get(i);
            labels[i]=(item.linked?"Amount differs":"Possible match")+" · "+day(item.time)+" · "+item.place+" · "+a.amount(item.cents)+" → "+a.amount(item.fill.cents);
        }
        new AlertDialog.Builder(a).setTitle("Review fuel expenses").setItems(labels,(d,i)->{
            Review item=pending.get(i);Fill f=item.fill;
            AlertDialog.Builder confirm=new AlertDialog.Builder(a)
                .setTitle(item.linked?"Review linked amount":"Same purchase?")
                .setMessage("Spend · "+day(item.time)+" · "+item.place+" · "+a.amount(item.cents)+"\nFW Fuel · "+day(f.time)+" · "+item.name+" · "+f.station+" · "+a.amount(f.cents)+"\n"+f.basis+
                        (item.linked?"\nOnly the amount will change if you choose Use Fuel amount.":"\nLink existing keeps the manual expense. Keep both adds a separate payment."))
                .setNegativeButton("Leave unchanged",null)
                .setPositiveButton(item.linked?"Use Fuel amount":"Link existing",(x,y)->resolve(item,false,selection));
            if(!item.linked)confirm.setNeutralButton("Keep both",(x,y)->resolve(item,true,selection));
            confirm.show();
        }).setNegativeButton("Later",null).show();
    }
    void resolve(Review item,boolean both,String selection){
        if(!busy.compareAndSet(false,true)){msg("Sync busy. Try again.");return;}
        new Thread(()->{
            boolean ok=false;
            try(MainActivity.Store store=new MainActivity.Store(a.getApplicationContext())){
                SQLiteDatabase db=store.getWritableDatabase();db.beginTransaction();
                try{
                    if(!selection.equals(raw())||(!item.linked&&seen(db,item.fill.id)))throw new IllegalStateException();
                    if(both){
                        if(item.linked)throw new IllegalStateException();
                        try(Cursor c=db.query("spend",new String[]{"_id"},UNCHANGED,item.snapshot(),null,null,null)){
                            if(!c.moveToFirst())throw new IllegalStateException();
                        }
                        add(db,item.fill,item.name);
                    }else{
                        ContentValues changes=new ContentValues();
                        if(item.linked)changes.put("cents",item.fill.cents);else changes.put("fuel_source",item.fill.id);
                        if(db.update("spend",changes,UNCHANGED,item.snapshot())!=1)throw new IllegalStateException();
                        if(!item.linked){
                            ContentValues marker=new ContentValues();marker.put("source_id",item.fill.id);
                            db.insertOrThrow("fuel_seen",null,marker);
                        }
                    }
                    db.setTransactionSuccessful();
                }finally{db.endTransaction();}
                ok=true;
            }catch(Exception e){msg("Could not confirm this match. Sync again to refresh the list.");}
            finally{busy.set(false);}
            if(ok)ui(()->{a.refresh();sync(true);});
        },"spend-fuel-review").start();
    }
    void sync(boolean manual){
        final String raw=raw();final JSONObject selection=selected();if(selection.length()==0){if(manual)msg("Select personal vehicles first");return;}
        if(!busy.compareAndSet(false,true)){if(manual)msg("Fuel sync already running");return;}
        new Thread(()->{int added=0;List<Review> pending=new ArrayList<>();MainActivity.Store store=null;try{
            Map<String,String> names=new HashMap<>();for(Vehicle v:vehicles())names.put(v.id,v.label);
            List<Fill> fills=fills(selection);
            store=new MainActivity.Store(a.getApplicationContext());SQLiteDatabase db=store.getWritableDatabase();db.beginTransaction();
            try{
                if(!raw.equals(raw()))return;
                for(Fill f:fills){
                    if(!names.containsKey(f.vehicle))continue;
                    try(Cursor linked=db.rawQuery(LINKED,new String[]{f.id})){
                        if(linked.moveToFirst()){
                            if(linked.getLong(1)!=f.cents)pending.add(new Review(f,names.get(f.vehicle),linked,true));
                            continue;
                        }
                    }
                    if(seen(db,f.id))continue;
                    LocalDate day=Instant.ofEpochMilli(f.time).atZone(ZoneId.systemDefault()).toLocalDate();
                    long start=day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),end=day.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
                    try(Cursor dup=db.rawQuery(CANDIDATES,new String[]{Long.toString(f.cents),Long.toString(start),Long.toString(end)})){
                        if(dup.moveToFirst()){
                            do{pending.add(new Review(f,names.get(f.vehicle),dup,false));}while(dup.moveToNext());
                            continue;
                        }
                    }
                    add(db,f,names.get(f.vehicle));added++;
                }db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            final int imported=added;ui(()->{
                if(imported>0)a.refresh();
                if(manual||imported>0||!pending.isEmpty())Toast.makeText(a,imported+" fuel expense(s) added"+(!pending.isEmpty()?" · "+pending.size()+" to review in Settings → Sync & review fuel":""),Toast.LENGTH_LONG).show();
                if(manual&&!pending.isEmpty())review(pending,raw);
            });
        }catch(Exception e){if(manual)msg("Fuel sync failed. Check that FW Fuel is updated.");}finally{if(store!=null)store.close();busy.set(false);}},"spend-fuel-sync").start();
    }
}
