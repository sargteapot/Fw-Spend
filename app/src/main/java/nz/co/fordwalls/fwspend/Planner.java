package nz.co.fordwalls.fwspend;

import android.app.*;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.*;

final class Planner {
    final MainActivity a;
    static final String[] LABELS={"Goals","Wishlist","Upcoming bills"};
    static final String[] REPEAT={"Once","Weekly","Fortnightly","Monthly","Yearly"};
    int tab=0;
    LinearLayout content; AlertDialog page;
    Planner(MainActivity a){this.a=a;}
    static void createTable(SQLiteDatabase d){
        d.execSQL("CREATE TABLE IF NOT EXISTS plans (_id INTEGER PRIMARY KEY AUTOINCREMENT, kind INTEGER NOT NULL, name TEXT NOT NULL, cents INTEGER NOT NULL CHECK(cents>0), saved INTEGER NOT NULL DEFAULT 0 CHECK(saved>=0), due TEXT NOT NULL DEFAULT '', repeat_mode INTEGER NOT NULL DEFAULT 0, anchor INTEGER NOT NULL DEFAULT 1, done INTEGER NOT NULL DEFAULT 0)");
    }
    static class Item {
        long id,cents,saved;int kind,repeat,anchor;String name,due;boolean done;
        Item(Cursor c){id=c.getLong(0);kind=c.getInt(1);name=c.getString(2);cents=c.getLong(3);saved=c.getLong(4);due=c.getString(5);repeat=c.getInt(6);anchor=c.getInt(7);done=c.getInt(8)!=0;}
    }
    List<Item> items(){
        List<Item> result=new ArrayList<>();
        try(Cursor c=a.store.getReadableDatabase().query("plans",new String[]{"_id","kind","name","cents","saved","due","repeat_mode","anchor","done"},"kind=?",new String[]{Integer.toString(tab)},null,null,"done ASC, due ASC, _id DESC")){while(c.moveToNext())result.add(new Item(c));}
        return result;
    }
    Button button(String title){return a.button(title,title.startsWith("+")||title.equals("Mark paid")||title.equals("Purchased"));}
    String displayDate(String iso){return LocalDate.parse(iso).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM));}
    void show(){
        LinearLayout root=a.column();root.setPadding(a.dp(14),a.dp(4),a.dp(14),a.dp(12));
        Spinner choice=new Spinner(a);choice.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_spinner_dropdown_item,LABELS));root.addView(choice);Button calendar=button("Bill calendar / payday forecast");a.wide(root,calendar);calendar.setOnClickListener(v->new BillCalendar(a).show());Button reminder=button("Bill reminders");a.wide(root,reminder);reminder.setOnClickListener(v->BillReminder.settings(a));
        Button add=button("+ Add");root.addView(add);add.setOnClickListener(v->edit(null));
        ScrollView scroll=new ScrollView(a);content=a.column();scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,Math.min(a.dp(380),a.getResources().getDisplayMetrics().heightPixels/2)));
        choice.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int pos,long id){tab=pos;render();}});
        page=new AlertDialog.Builder(a).setTitle("Planning").setView(root).setPositiveButton("Close",null).create();page.show();render();
    }
    void render(){
        content.removeAllViews();List<Item> items=items();BigDecimal total=BigDecimal.ZERO;
        for(Item i:items)if(!i.done)total=total.add(BigDecimal.valueOf(tab==0?Math.max(0,i.cents-i.saved):i.cents,2));
        String heading=tab==0?"Remaining to save":tab==1?"Wishlist total":"Outstanding scheduled bills";
        content.addView(a.text(heading,14,a.MUTED));content.addView(a.text(a.money.format(total),26,a.INK));
        if(tab==2)content.addView(a.text("One next payment per bill; future repeats are not included.",12,a.MUTED));
        if(items.isEmpty())content.addView(a.text("Nothing here yet.",16,a.MUTED));
        for(Item i:items){
            LinearLayout card=a.column();card.setPadding(a.dp(12),a.dp(10),a.dp(12),a.dp(8));card.setBackground(a.surface(a.PANEL,a.BG,a.EDGE,16));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=a.dp(8);content.addView(card,lp);
            card.addView(a.text(i.name,18,a.INK));
            if(i.kind==0){
                card.addView(a.text(a.amount(i.saved)+" saved / "+a.amount(i.cents),15,a.INK));
                ProgressBar bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(1000);bar.setProgress((int)Math.min(1000,Math.round(1000.0*i.saved/i.cents)));card.addView(bar);
                if(i.saved>=i.cents)card.addView(a.text("Goal reached",13,a.MUTED));
            }else{
                card.addView(a.text(a.amount(i.cents)+(i.done?(i.kind==2?" · Paid":" · Purchased"):""),17,a.INK));
                if(i.kind==2&&!i.done){boolean late=LocalDate.parse(i.due).isBefore(LocalDate.now());card.addView(a.text((late?"OVERDUE · ":"Due ")+displayDate(i.due)+" · "+REPEAT[i.repeat],14,late?0xffffa4a4:a.MUTED));}
            }
            if(i.kind==0&&!i.due.isEmpty())card.addView(a.text("Target "+displayDate(i.due),13,a.MUTED));
            LinearLayout row=new LinearLayout(a);Button edit=button("Edit");row.addView(edit,new LinearLayout.LayoutParams(0,-2,1));edit.setOnClickListener(v->edit(i));
            if(i.kind!=0&&!i.done){Button pay=button(i.kind==2?"Mark paid":"Purchased");row.addView(pay,new LinearLayout.LayoutParams(0,-2,1));pay.setOnClickListener(v->pay(i));}
            card.addView(row);
        }
    }
    EditText field(LinearLayout form,String hint,String value,boolean numeric){EditText e=new EditText(a);e.setHint(hint);e.setSingleLine(true);e.setInputType(numeric?InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL:InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);e.setText(value);a.field(e);a.label(form,hint,e);return e;}
    long cents(EditText e,boolean zero){
        String raw=e.getText().toString().trim().replace(',','.');
        if(zero&&raw.isEmpty())return 0;
        try{if(!raw.matches("[0-9]+(\\.[0-9]{1,2})?|\\.[0-9]{1,2}"))throw new NumberFormatException();long n=new BigDecimal(raw).movePointRight(2).longValueExact();if(n<0||(!zero&&n==0))throw new NumberFormatException();return n;}catch(RuntimeException ex){e.setError(zero?"Enter a non-negative amount":"Enter a positive amount");return -1;}
    }
    String raw(long n){return BigDecimal.valueOf(n,2).toPlainString();}
    void edit(Item item){
        final int kind=item==null?tab:item.kind;
        LinearLayout form=a.column();form.setPadding(a.dp(20),a.dp(8),a.dp(20),a.dp(10));
        EditText name=field(form,kind==2?"Bill name / payee":kind==0?"Goal name":"Item name",item==null?"":item.name,false);
        EditText cost=field(form,kind==0?"Target amount (NZD)":kind==1?"Estimated price (NZD)":"Expected payment (NZD)",item==null?"":raw(item.cents),true);
        EditText saved=kind==0?field(form,"Amount saved (NZD)",item==null?"":raw(item.saved),true):null;
        final LocalDate[] due={item!=null&&!item.due.isEmpty()?LocalDate.parse(item.due):kind==2?LocalDate.now():null};
        Button date=button("");boolean hasDate=kind!=1;Runnable update=()->date.setText(due[0]==null?"Set optional target date":(kind==2?"Due ":"Target ")+displayDate(due[0].toString()));update.run();
        if(hasDate){form.addView(date);date.setOnClickListener(v->{LocalDate d=due[0]==null?LocalDate.now():due[0];new DatePickerDialog(a,(p,y,m,day)->{due[0]=LocalDate.of(y,m+1,day);update.run();},d.getYear(),d.getMonthValue()-1,d.getDayOfMonth()).show();});}
        if(kind==0){Button clear=button("Clear target date");form.addView(clear);clear.setOnClickListener(v->{due[0]=null;update.run();});}
        Spinner repeat=new Spinner(a);repeat.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_spinner_dropdown_item,REPEAT));if(kind==2){form.addView(repeat);repeat.setSelection(item==null?0:item.repeat);}
        ScrollView scroll=new ScrollView(a);scroll.addView(form);
        AlertDialog.Builder b=new AlertDialog.Builder(a).setTitle(item==null?"Add "+(kind==0?"goal":kind==1?"wishlist item":"bill"):"Edit").setView(scroll).setNegativeButton("Cancel",null).setPositiveButton("Save",null);
        if(item!=null)b.setNeutralButton("Delete",null);
        AlertDialog d=b.create();d.show();
        d.getButton(-1).setOnClickListener(v->{
            String n=name.getText().toString().trim();if(n.isEmpty()){name.setError("Enter a name");return;}
            long target=cents(cost,false),balance=saved==null?0:cents(saved,true);if(target<0||balance<0)return;
            String when=due[0]==null?"":due[0].toString();ContentValues cv=new ContentValues();cv.put("kind",kind);cv.put("name",n);cv.put("cents",target);cv.put("saved",balance);cv.put("due",when);cv.put("repeat_mode",kind==2?repeat.getSelectedItemPosition():0);
            cv.put("anchor",due[0]==null?1:item!=null&&when.equals(item.due)?item.anchor:due[0].getDayOfMonth());
            try{SQLiteDatabase db=a.store.getWritableDatabase();if(item==null)db.insertOrThrow("plans",null,cv);else db.update("plans",cv,"_id=?",new String[]{Long.toString(item.id)});d.dismiss();render();BillReminder.ensure(a);}catch(android.database.SQLException ex){Toast.makeText(a,"Could not save",Toast.LENGTH_LONG).show();}
        });
        if(item!=null)d.getButton(-3).setOnClickListener(v->new AlertDialog.Builder(a).setTitle("Delete "+item.name+"?").setMessage("Existing spending history will not be changed.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(x,w)->{try{a.store.getWritableDatabase().delete("plans","_id=?",new String[]{Long.toString(item.id)});d.dismiss();render();}catch(android.database.SQLException ex){Toast.makeText(a,"Could not delete",Toast.LENGTH_LONG).show();}}).show());
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }
    static LocalDate nextDue(LocalDate d,int repeat,int anchor){return SpendMath.nextDue(d,repeat,anchor);}
    ScrollView scrollForm(LinearLayout form){ScrollView s=new ScrollView(a);s.addView(form);return s;}
    void pay(Item item){
        LinearLayout form=a.column();form.setPadding(a.dp(20),a.dp(8),a.dp(20),a.dp(12));
        form.addView(a.text("Confirm the actual amount paid. This adds one entry to spending history.",14,a.MUTED));
        EditText paid=field(form,"Actual amount paid (NZD)",raw(item.cents),true);
        EditText merchant=field(form,"Where / payee",item.name,false);
        EditText what=field(form,"What (optional)",item.name,false);EditText cat=field(form,"Category",item.kind==2?"Bills":"Shopping",false);Button choose=button("Choose category");form.addView(choose);choose.setOnClickListener(v->{TreeSet<String> cats=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);cats.addAll(Arrays.asList(MainActivity.CATEGORIES));for(MainActivity.Entry e:a.entries)if(!e.category.isEmpty())cats.add(e.category);String[] options=cats.toArray(new String[0]);new AlertDialog.Builder(a).setTitle("Choose category").setItems(options,(x,n)->cat.setText(options[n])).setNegativeButton("Cancel",null).show();});
        Calendar time=Calendar.getInstance();Button date=button(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(LocalDate.now()));form.addView(date);
        date.setOnClickListener(v->new DatePickerDialog(a,(p,y,m,day)->{time.set(y,m,day);date.setText(displayDate(LocalDate.of(y,m+1,day).toString()));},time.get(Calendar.YEAR),time.get(Calendar.MONTH),time.get(Calendar.DAY_OF_MONTH)).show());
        AlertDialog d=new AlertDialog.Builder(a).setTitle(item.kind==2?"Record payment":"Record purchase").setView(scrollForm(form)).setNegativeButton("Cancel",null).setPositiveButton("Confirm",null).create();d.show();
        d.getButton(-1).setOnClickListener(v->{
            long amount=cents(paid,false);if(amount<0)return;String where=merchant.getText().toString().trim();if(where.isEmpty()){merchant.setError("Enter where");return;}
            SQLiteDatabase db=a.store.getWritableDatabase();boolean ok=false;db.beginTransaction();
            try{
                ContentValues change=new ContentValues();if(item.kind==2&&item.repeat>0)change.put("due",nextDue(LocalDate.parse(item.due),item.repeat,item.anchor).toString());else change.put("done",1);
                if(db.update("plans",change,"_id=? AND done=0 AND due=?",new String[]{Long.toString(item.id),item.due})!=1)throw new android.database.SQLException("Already recorded");
                ContentValues entry=new ContentValues();entry.put("cents",amount);entry.put("place",where);entry.put("category",cat.getText().toString().trim());entry.put("what",what.getText().toString().trim());entry.put("spent_at",time.getTimeInMillis());db.insertOrThrow("spend",null,entry);
                db.setTransactionSuccessful();ok=true;
            }catch(RuntimeException ex){Toast.makeText(a,"Payment could not be recorded",Toast.LENGTH_LONG).show();}finally{db.endTransaction();}
            if(ok){d.dismiss();a.refresh();render();BillReminder.ensure(a);}
        });
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }
}
