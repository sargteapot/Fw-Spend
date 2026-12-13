package nz.co.fordwalls.fwspend;
import android.app.*;
import android.widget.*;
import android.view.*;
import java.time.*;
import java.time.format.*;
import java.math.BigDecimal;
import java.util.*;

final class BillCalendar{
    final MainActivity a;
    final LocalDate today=LocalDate.now();
    LocalDate through=today.plusDays(30);
    LinearLayout content;Button date;
    BillCalendar(MainActivity a){this.a=a;}
    static class Due{
        final LocalDate day;final Planner.Item item;final boolean overdue,projected;
        Due(LocalDate d,Planner.Item i,boolean o,boolean p){day=d;item=i;overdue=o;projected=p;}
    }
    String fmt(LocalDate d){return d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM));}
    void show(){
        LinearLayout root=a.column();root.setPadding(a.dp(18),a.dp(8),a.dp(18),a.dp(16));root.addView(a.text("Choose your next payday or another date to see expected bills. Projections are not recorded as spending.",14,a.MUTED));
        date=a.button("",false);a.wide(root,date);date.setOnClickListener(v->{DatePickerDialog picker=new DatePickerDialog(a,(x,y,m,d)->{through=LocalDate.of(y,m+1,d);render();},through.getYear(),through.getMonthValue()-1,through.getDayOfMonth());ZoneId zone=ZoneId.systemDefault();picker.getDatePicker().setMinDate(SpendMath.boundary(today,zone));picker.getDatePicker().setMaxDate(SpendMath.boundary(today.plusDays(366),zone));picker.show();});
        LinearLayout shortcuts=new LinearLayout(a);Button week=a.button("Next 7 days",false),month=a.button("Next 30 days",false);a.weight(shortcuts,week);a.weight(shortcuts,month);a.wide(root,shortcuts);week.setOnClickListener(v->{through=today.plusDays(7);render();});month.setOnClickListener(v->{through=today.plusDays(30);render();});
        content=a.column();root.addView(content);ScrollView scroll=new ScrollView(a);scroll.addView(root);render();new AlertDialog.Builder(a).setTitle("Bill calendar").setView(scroll).setPositiveButton("Close",null).show();
    }
    void render(){
        date.setText("Through "+fmt(through));content.removeAllViews();Planner p=new Planner(a);p.tab=2;
        List<Due> due=new ArrayList<>();BigDecimal arrears=BigDecimal.ZERO,upcoming=BigDecimal.ZERO;
        for(Planner.Item i:p.items()){if(i.done)continue;LocalDate day=LocalDate.parse(i.due);BigDecimal cost=BigDecimal.valueOf(i.cents,2);
            if(day.isBefore(today)){due.add(new Due(day,i,true,false));arrears=arrears.add(cost);}
            for(LocalDate d:SpendMath.forecast(day,today,through,i.repeat,i.anchor)){due.add(new Due(d,i,false,!d.equals(day)));upcoming=upcoming.add(cost);}
        }
        a.gap(content,12);content.addView(a.text("Required through "+fmt(through),13,a.MUTED));content.addView(a.bold(a.money.format(upcoming.add(arrears)),30,a.INK));
        content.addView(a.text("Overdue: "+a.money.format(arrears)+" · Scheduled: "+a.money.format(upcoming),14,a.ACCENT));content.addView(a.text("Overdue includes the recorded next unpaid occurrence only. Later recurring dates are estimates, not proof of missed payments.",12,a.MUTED));
        due.sort(Comparator.comparing((Due d)->d.day).thenComparing(d->d.item.name,String.CASE_INSENSITIVE_ORDER));
        if(due.isEmpty())content.addView(a.text("No bills due in this window.",16,a.MUTED));
        LocalDate last=null;for(Due d:due){if(!d.day.equals(last)){a.gap(content,12);content.addView(a.bold((d.overdue?"OVERDUE · ":"")+fmt(d.day),14,d.overdue?0xffffa4a4:a.ACCENT));last=d.day;}
            LinearLayout row=new LinearLayout(a);row.setPadding(a.dp(10),a.dp(10),a.dp(10),a.dp(10));row.setBackground(a.surface(a.PANEL,a.BG,a.EDGE,12));LinearLayout label=a.column();label.addView(a.bold(d.item.name,15,a.INK));label.addView(a.text(d.projected?"Estimated repeat":d.overdue?"Unpaid occurrence":"Scheduled payment",12,a.MUTED));row.addView(label,new LinearLayout.LayoutParams(0,-2,1));row.addView(a.bold(a.amount(d.item.cents),15,a.INK));a.wide(content,row);
        }
    }
}
