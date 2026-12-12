package org.telegram.ui;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.telegram.ui.Components.AccountTilesView;
import org.telegram.ui.Components.LocalAccountTiles;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.ArrayList;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class AccountTilesTest {
    @Test public void twoByTwoPagesRetainAccountIdentityAndEditing() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
            int[] selected={-1},edited={-1};
            AccountTilesView tiles=new AccountTilesView(context,new AccountTilesView.Delegate(){
                public View photo(AccountTilesView.Account account){return new View(context);}
                public void select(AccountTilesView.Account account){selected[0]=account.index;}
                public void edit(AccountTilesView.Account account){edited[0]=account.index;}
            });
            ArrayList<AccountTilesView.Account> accounts=new ArrayList<>();
            for(int i=0;i<7;i++)accounts.add(new AccountTilesView.Account(i,1234567890L+i,"Account "+i,i==6?"Bot API":"Personal"));
            tiles.setAccounts(accounts);
            for(int widthDp:new int[]{320,430}){
                int width=Math.round(widthDp*context.getResources().getDisplayMetrics().density);
                tiles.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2000,View.MeasureSpec.AT_MOST));
                tiles.layout(0,0,width,tiles.getMeasuredHeight());
                assertEquals(3,tiles.getChildCount()); // two rows plus controls
                int height=tiles.getHeight();
                LinearLayout first=(LinearLayout)tiles.getChildAt(0),second=(LinearLayout)tiles.getChildAt(1);
                assertEquals(2,first.getChildCount());assertEquals(2,second.getChildCount());
                LinearLayout tile=(LinearLayout)first.getChildAt(0);
                assertEquals(tile.getHeight(),tile.getChildAt(0).getHeight());
                assertTrue(tile.getWidth()>tile.getChildAt(0).getWidth());
                assertTrue(first.getChildAt(0).getRight()<first.getChildAt(1).getLeft());
                LinearLayout info=(LinearLayout)tile.getChildAt(1);
                assertEquals(3,info.getChildCount());
                assertEquals("ID: 1234567890",((TextView)info.getChildAt(1)).getText().toString());
                tile.performClick();assertEquals(0,selected[0]);tile.performLongClick();assertEquals(0,edited[0]);
                tiles.showPage(1);assertEquals(1,tiles.getPage());assertEquals(2,tiles.getPageCount());
                LinearLayout nextRow=(LinearLayout)tiles.getChildAt(0);
                nextRow.getChildAt(0).performClick();assertEquals(4,selected[0]);
                nextRow.getChildAt(0).performLongClick();assertEquals(4,edited[0]);
                tiles.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2000,View.MeasureSpec.AT_MOST));
                assertEquals(height,tiles.getMeasuredHeight());
                tiles.showPage(99);assertEquals(1,tiles.getPage());tiles.showPage(-1);assertEquals(0,tiles.getPage());
            }
            tiles.setAccounts(accounts.subList(0,1));assertEquals(1,tiles.getPageCount());assertEquals(1,tiles.getChildCount());
        });
    }
    @Test public void localOverridesPersistWithoutChangingRemoteIdentity() {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        LocalAccountTiles store=new LocalAccountTiles(context);store.reset(23,9912345);
        store.setName(23,9912345,"My local name");store.userbot(23,9912345,true);
        LocalAccountTiles restored=new LocalAccountTiles(context);
        assertEquals("My local name",restored.displayName(23,9912345,"Remote name"));
        assertEquals("Userbot",restored.type(23,9912345,false));assertEquals("Bot API",restored.type(23,9912345,true));
        assertEquals("Remote name",restored.displayName(23,9912346,"Remote name"));
        assertEquals("Personal",restored.type(22,9912345,false));
        try {
            java.io.File photo=new java.io.File(restored.photoDirectory(),"test-local-photo.jpg");
            try(java.io.FileOutputStream stream=new java.io.FileOutputStream(photo)){stream.write(new byte[]{1,2,3});}
            restored.photo(23,9912345,photo.getAbsolutePath());
            assertEquals(photo.getAbsolutePath(),new LocalAccountTiles(context).photo(23,9912345));
            restored.reset(23,9912345);assertFalse(photo.exists());assertNull(restored.photo(23,9912345));
        } catch(java.io.IOException error){throw new AssertionError(error);}
        restored.reset(23,9912345);
        assertEquals("Remote name",restored.displayName(23,9912345,"Remote name"));assertEquals("Personal",restored.type(23,9912345,false));
    }
}
