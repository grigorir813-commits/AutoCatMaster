package com.autocat.master
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.*
class MainActivity : Activity() {
 override fun onCreate(b: Bundle?) { super.onCreate(b); val p=getSharedPreferences("cfg",MODE_PRIVATE); val box=LinearLayout(this).apply { orientation=1; setPadding(48,48,48,48) }
 fun label(s:String)=TextView(this).apply { text=s; textSize=16f; box.addView(this) }
 fun button(s:String,f:()->Unit){box.addView(Button(this).apply{text=s;setOnClickListener{f()}})}
 fun toggle(k:String,s:String){box.addView(Switch(this).apply{text=s;isChecked=p.getBoolean(k,false);setOnCheckedChangeListener{_,v->p.edit().putBoolean(k,v).apply()}})}
 label("AUTO CAT MASTER").textSize=26f; button("Aktifkan Aksesibilitas"){startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))}; button("Tampilkan tombol mengambang"){BotService.instance?.showButton() ?: Toast.makeText(this,"Aktifkan layanan dahulu",0).show()}; button("STOP AUTO"){BotService.instance?.stop("Dihentikan")}; toggle("buy","AUTO BUY");toggle("merge","AUTO MERGE");toggle("money","AUTO MONEY");toggle("upgrade","AUTO UPGRADE");setContentView(ScrollView(this).apply{addView(box)}) }
}
