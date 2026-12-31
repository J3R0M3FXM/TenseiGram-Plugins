package org.telegram.ui;

import android.content.DialogInterface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.telegram.ui.ActionBar.AlertDialog;

/** Shared Telegram shell and Storage Details content styles for storage dialogs. */
final class ColdStorageDialog {
    private final ColdStorageSurface style;
    private final AlertDialog.Builder builder;
    private View custom;
    private CharSequence message;
    private CharSequence[] items;
    private DialogInterface.OnClickListener choose;

    ColdStorageDialog(ColdStorageSurface style) {
        this.style=style;
        builder=new AlertDialog.Builder(style.getContext());
    }
    ColdStorageDialog setTitle(CharSequence title){builder.setTitle(title);return this;}
    ColdStorageDialog setView(View v){custom=v;return this;}
    ColdStorageDialog setMessage(CharSequence s){message=s;return this;}
    ColdStorageDialog setItems(CharSequence[] labels,DialogInterface.OnClickListener click){
        items=labels;choose=click;return this;
    }
    ColdStorageDialog setOnCancelListener(DialogInterface.OnCancelListener cancel){builder.setOnCancelListener(cancel);return this;}
    ColdStorageDialog setPositiveButton(String s,AlertDialog.OnButtonClickListener l){builder.setPositiveButton(s,l);return this;}
    ColdStorageDialog setNegativeButton(String s,AlertDialog.OnButtonClickListener l){builder.setNegativeButton(s,l);return this;}
    ColdStorageDialog setNeutralButton(String s,AlertDialog.OnButtonClickListener l){builder.setNeutralButton(s,l);return this;}
    AlertDialog create(){
        if(message==null&&items==null&&custom!=null)return builder.setView(custom).create();
        LinearLayout content=new LinearLayout(style.getContext());
        content.setOrientation(LinearLayout.VERTICAL);
        content.setBackgroundColor(style.paper);
        if(message!=null)content.addView(style.dialogText(message.toString(),false));
        if(custom!=null){
            if(custom instanceof ScrollView){
                ViewGroup scroll=(ViewGroup)custom;
                View inner=scroll.getChildAt(0);
                scroll.removeView(inner);custom=inner;
            }
            content.addView(custom,-1,-2);
        }
        AlertDialog[] ref=new AlertDialog[1];
        if(items!=null)for(int i=0;i<items.length;i++){
            final int index=i;
            style.rule(content);
            TextView option=style.dialogText(items[i].toString(),true);
            option.setOnClickListener(v->{ref[0].dismiss();choose.onClick(ref[0],index);});
            content.addView(option,-1,-2);
        }
        style.rule(content);
        ScrollView scroll=new ScrollView(style.getContext());
        scroll.addView(content);
        ref[0]=builder.setView(scroll).create();
        return ref[0];
    }
    AlertDialog show(){AlertDialog dialog=create();dialog.show();return dialog;}
}
