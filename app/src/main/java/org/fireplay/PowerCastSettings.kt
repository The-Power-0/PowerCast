package org.fireplay

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** A single TV-native settings surface. Categories and controls have explicit
 * focus routing; values change in place without replacing the focused row. */
class PowerCastSettings(
    private val activity: Activity,
    private val sections: List<Section>,
    initialSection: Int,
    private val onSection: (Int) -> Unit
) : Dialog(activity, android.R.style.Theme_Material_NoActionBar) {
    data class Section(val title: String, val subtitle: String, val rows: () -> List<Row>)
    data class Row(val title: String, val description: String = "",
                   val value: () -> String = { "" },
                   val adjust: ((Int) -> Unit)? = null,
                   val action: (() -> Unit)? = null)
    private val rail = LinearLayout(activity)
    private val content = LinearLayout(activity)
    private val scroll = ScrollView(activity)
    private val title = text("", 29f, Color.WHITE, true)
    private val subtitle = text("", 15f, 0xffa9aab4.toInt())
    private val railViews = ArrayList<TextView>()
    private val controls = ArrayList<View>()
    private val values = ArrayList<Pair<TextView,Row>>()
    private var current = initialSection.coerceIn(0, sections.lastIndex)
    private var inControls = false
    private var rendered = -1

    private fun dp(v: Int) = (v*activity.resources.displayMetrics.density+.5f).toInt()
    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(activity).apply {
            text=value; textSize=size; setTextColor(color); includeFontPadding=false
            if(bold)typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
        }
    private fun background(color: Int, stroke: Int = Color.TRANSPARENT) = GradientDrawable().apply {
        setColor(color); cornerRadius=dp(10).toFloat()
        setStroke(dp(2),stroke)
    }
    private fun focusBackground(view: View, selected: Boolean = false) {
        view.background = if(view.hasFocus()) background(0xff3a1525.toInt(),0xffff5077.toInt())
            else background(if(selected)0xff261721.toInt() else 0xff151720.toInt())
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root=LinearLayout(activity).apply {
            orientation=LinearLayout.VERTICAL; setBackgroundColor(0xff0c0e15.toInt())
            setPadding(dp(28),dp(20),dp(28),dp(14))
        }
        val header=LinearLayout(activity).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        header.addView(text("PowerCast",27f,0xffff426a.toInt(),true),
            LinearLayout.LayoutParams(0,-2,1f))
        header.addView(text("SETTINGS",14f,0xffced0d9.toInt(),true))
        root.addView(header,LinearLayout.LayoutParams(-1,dp(44)))
        val main=LinearLayout(activity).apply { orientation=LinearLayout.HORIZONTAL }
        root.addView(main,LinearLayout.LayoutParams(-1,0,1f))
        rail.orientation=LinearLayout.VERTICAL
        rail.setPadding(0,dp(10),dp(12),0)
        main.addView(rail,LinearLayout.LayoutParams(dp(190),-1))
        val body=LinearLayout(activity).apply {
            orientation=LinearLayout.VERTICAL; setPadding(dp(18),dp(12),0,0)
        }
        main.addView(body,LinearLayout.LayoutParams(0,-1,1f))
        body.addView(title)
        body.addView(subtitle,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(4);bottomMargin=dp(14) })
        scroll.isFillViewport=false
        scroll.isFocusable=false
        scroll.isFocusableInTouchMode=false
        scroll.isVerticalScrollBarEnabled=true
        content.orientation=LinearLayout.VERTICAL
        scroll.addView(content,ViewGroup.LayoutParams(-1,-2))
        body.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        root.addView(text("↑ ↓ Navigate     ← → Adjust     OK Select     BACK Categories / close",13f,0xff989ba8.toInt()),
            LinearLayout.LayoutParams(-1,dp(26)).apply { topMargin=dp(8) })

        sections.forEachIndexed { index, section ->
            val view=text(section.title,18f,Color.WHITE,true).apply {
                id=View.generateViewId(); gravity=Gravity.CENTER_VERTICAL; setPadding(dp(14),0,dp(8),0)
                isFocusable=true; isClickable=true
            }
            railViews.add(view)
            rail.addView(view,LinearLayout.LayoutParams(-1,dp(49)).apply { bottomMargin=dp(7) })
            view.setOnFocusChangeListener { _, focused ->
                if(focused){
                    inControls=false
                    select(index)
                }
                refreshRail()
            }
            view.setOnClickListener { select(index); enterControls() }
            view.setOnKeyListener { _,key,event ->
                if(event.action!=KeyEvent.ACTION_DOWN)return@setOnKeyListener false
                when(key){
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {enterControls();true}
                    KeyEvent.KEYCODE_DPAD_UP -> {railViews[(index-1).coerceAtLeast(0)].requestFocus();true}
                    KeyEvent.KEYCODE_DPAD_DOWN -> {railViews[(index+1).coerceAtMost(railViews.lastIndex)].requestFocus();true}
                    KeyEvent.KEYCODE_DPAD_LEFT -> true
                    else -> false
                }
            }
        }
        setContentView(root)
        window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT)
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        select(current)
        railViews[current].requestFocus()
    }

    private fun select(index: Int) {
        current=index; onSection(index)
        if(rendered==index){refreshValues();return}
        rendered=index
        val section=sections[index]
        title.text=section.title;subtitle.text=section.subtitle
        content.removeAllViews();controls.clear();values.clear()
        section.rows().forEach { row ->
            val line=LinearLayout(activity).apply {
                orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL
                id=View.generateViewId(); isFocusable=row.adjust!=null||row.action!=null
                isClickable=isFocusable
                setPadding(dp(15),dp(11),dp(14),dp(11))
            }
            val label=LinearLayout(activity).apply { orientation=LinearLayout.VERTICAL }
            label.addView(text(row.title,18f,Color.WHITE,true))
            if(row.description.isNotEmpty()) label.addView(text(row.description,13f,0xffb2b4be.toInt()),
                LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(4) })
            line.addView(label,LinearLayout.LayoutParams(0,-2,1f))
            val value=text(row.value(),17f,0xffff9bb1.toInt(),true).apply {
                gravity=Gravity.END or Gravity.CENTER_VERTICAL; maxLines=2;ellipsize=TextUtils.TruncateAt.END
            }
            if(row.adjust!=null||row.action!=null) {
                line.addView(value,LinearLayout.LayoutParams(dp(205),-2).apply { marginStart=dp(13) })
                values.add(value to row)
                val focusIndex=controls.size
                controls.add(line)
                line.setOnFocusChangeListener { _,focused ->
                    if(focused)inControls=true
                    focusBackground(line)
                }
                line.setOnClickListener {
                    if(row.adjust!=null)row.adjust.invoke(1) else row.action?.invoke()
                    refreshValues()
                }
                line.setOnKeyListener { _,key,event ->
                    if(event.action!=KeyEvent.ACTION_DOWN)return@setOnKeyListener false
                    when(key){
                        KeyEvent.KEYCODE_DPAD_UP -> {controls[(focusIndex-1).coerceAtLeast(0)].requestFocus();true}
                        KeyEvent.KEYCODE_DPAD_DOWN -> {controls[(focusIndex+1).coerceAtMost(controls.lastIndex)].requestFocus();true}
                        KeyEvent.KEYCODE_DPAD_LEFT -> {if(row.adjust!=null){row.adjust.invoke(-1);refreshValues()}else backToRail();true}
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {if(row.adjust!=null){row.adjust.invoke(1);refreshValues()};true}
                        else -> false
                    }
                }
            } else if(row.value().isNotEmpty()) {
                label.addView(text(row.value(),14f,0xffc9cbd5.toInt()),LinearLayout.LayoutParams(-1,-2).apply {topMargin=dp(8)})
            }
            focusBackground(line)
            content.addView(line,LinearLayout.LayoutParams(-1,-2).apply {bottomMargin=dp(8)})
        }
        scroll.scrollTo(0,0)
        refreshRail();refreshValues()
    }

    private fun refreshRail() { railViews.forEachIndexed { i,v -> focusBackground(v,i==current) } }
    private fun refreshValues(){values.forEach { (view,row) -> view.text=if(row.adjust!=null)"‹  ${row.value()}  ›" else row.value() }}
    fun refresh() { if(isShowing)refreshValues() }
    fun rebuildPage() {
        if(!isShowing)return
        rendered=-1;select(current);enterControls()
    }
    private fun enterControls(){if(controls.isNotEmpty()){inControls=true;controls.first().requestFocus()}}
    private fun backToRail(){inControls=false;railViews[current].requestFocus()}
    override fun onBackPressed() { if(inControls)backToRail() else dismiss() }
    override fun onKeyDown(keyCode: Int,event: KeyEvent): Boolean {
        if(keyCode==KeyEvent.KEYCODE_MENU){dismiss();return true}
        return super.onKeyDown(keyCode,event)
    }
}
