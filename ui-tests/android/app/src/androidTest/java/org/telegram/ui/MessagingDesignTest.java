package org.telegram.ui;

import static org.junit.Assert.*;

import android.content.Intent;
import android.graphics.Bitmap;
import android.view.View;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class MessagingDesignTest {
  private ActivityScenario<MessagingDesignCheckActivity> open(
      String screen, boolean dark, float scale) {
    Intent i =
        new Intent(
            InstrumentationRegistry.getInstrumentation().getTargetContext(),
            MessagingDesignCheckActivity.class);
    i.putExtra("screen", screen);
    i.putExtra("dark", dark);
    i.putExtra("fontScale", scale);
    return ActivityScenario.launch(i);
  }

  private void screenshot(MessagingDesignCheckActivity activity, String name) {
    try {
      View decor = activity.getWindow().getDecorView();
      Bitmap image =
          Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
      decor.draw(new android.graphics.Canvas(image));
      android.content.ContentValues values = new android.content.ContentValues();
      values.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name + ".png");
      values.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "image/png");
      values.put(
          android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Download/OneGramUiChecks");
      values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1);
      android.net.Uri uri =
          activity
              .getContentResolver()
              .insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
      assertNotNull(uri);
      try (OutputStream out = activity.getContentResolver().openOutputStream(uri)) {
        assertNotNull(out);
        assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, out));
      }
      values.clear();
      values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0);
      activity.getContentResolver().update(uri, values, null, null);
      image.recycle();
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }

  @Test
  public void deepLinksPersistAndPackTwoPerRow() {
    try (ActivityScenario<MessagingDesignCheckActivity> scenario = open("composer", false, 1f)) {
      scenario.onActivity(a -> {
        try {
          org.json.JSONArray input = new org.json.JSONArray();
          for (int i = 0; i < 3; i++) {
            input.put(new org.json.JSONObject().put("text", "Open " + i)
                .put("url", "tg://resolve?domain=primenetworkphbot&start=order" + i));
          }
          a.composer.links.restore(input.toString());
          a.composer.links.restore(a.composer.links.collect(false).toString());
          org.json.JSONArray links = a.composer.links.collect(true);
          assertEquals(3, links.length());
          assertEquals(1, links.getJSONObject(0).getInt("row"));
          assertEquals(1, links.getJSONObject(1).getInt("row"));
          assertEquals(2, links.getJSONObject(2).getInt("row"));
          assertEquals("https://t.me/primenetworkphbot?start=order0", links.getJSONObject(0).getString("url"));
          input.getJSONObject(0).put("url", "tg://settings");
          a.composer.links.restore(input.toString());
          try {
            a.composer.links.collect(true);
            fail("Unexpected deep-link handler");
          } catch (IOException expected) { /* rejected */ }
        } catch (Exception e) { throw new AssertionError(e); }
      });
    }
  }

  @Test
  public void firstStoryCopyKeepsPhotoForChatsAndX() throws IOException {
    File root = new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getFilesDir(),
        "composer-test");
    org.telegram.ui.Components.ComposerDraftStore store =
        new org.telegram.ui.Components.ComposerDraftStore(root);
    String id = store.create(123);
    try {
      byte[] photo = {1, 2, 3, 4};
      File source = store.copyMedia(id, 123, new ByteArrayInputStream(photo), false);
      java.util.Properties record = store.read(id, 123);
      record.setProperty("media", source.getAbsolutePath());
      record.setProperty("story", "true");
      record.setProperty("x", "true");
      record.setProperty("targets1", "-11,-12,-13");
      record.setProperty("targets2", "-14");
      store.save(id, 123, record);
      assertFalse(new File(source.getParentFile(), "story-source.jpg").exists());
      File story = store.prepareStoryCopy(id, 123, false);
      assertArrayEquals(photo, java.nio.file.Files.readAllBytes(story.toPath()));
      assertTrue(story.delete());
      assertArrayEquals(photo, java.nio.file.Files.readAllBytes(source.toPath()));
      assertEquals("draft", store.read(id, 123).getProperty("state"));
    } finally {
      store.delete(id, 123);
    }
  }

  @Test
  public void numberedListsContinueAndExitOnEmptyEnter() {
    try (ActivityScenario<MessagingDesignCheckActivity> scenario = open("composer", false, 1f)) {
      scenario.onActivity(
          a -> {
            a.editor.setText("");
            a.editor.setSelection(0);
            a.textTools.toggleList(true);
            for (int i = 1; i <= 11; i++) {
              assertTrue(a.editor.getText().toString().endsWith(i + ". "));
              a.editor.getText().append("Item");
              a.editor.getText().append("\n");
            }
            assertTrue(a.editor.getText().toString().endsWith("12. "));
            a.editor.getText().append("\n");
            assertFalse(a.editor.getText().toString().endsWith("13. "));
            assertTrue(a.editor.getText().toString().endsWith("\n\n"));
            a.editor.setText("7. Custom");
            a.editor.setSelection(a.editor.length());
            a.editor.getText().append("\n");
            assertEquals("7. Custom\n8. ", a.editor.getText().toString());
            a.editor.getText().replace(10, 11, "9");
            assertTrue(a.editor.getText().toString().endsWith("9. "));
          });
    }
  }

  @Test
  public void bulletsToggleAndMiddleInsertionRenumbersFollowingItems() {
    try (ActivityScenario<MessagingDesignCheckActivity> scenario = open("composer", false, 1f)) {
      scenario.onActivity(
          a -> {
            a.editor.setText("Alpha\nBeta");
            a.editor.setSelection(0, a.editor.length());
            a.textTools.toggleList(false);
            assertEquals("• Alpha\n• Beta", a.editor.getText().toString());
            a.editor.setSelection(0, a.editor.length());
            a.textTools.toggleList(false);
            assertEquals("Alpha\nBeta", a.editor.getText().toString());
            a.editor.setSelection(a.editor.length());
            a.editor.getText().append("\n");
            assertEquals("Alpha\nBeta\n", a.editor.getText().toString());
            a.editor.setText("1. First\n2. Second");
            a.editor.setSelection(8);
            a.editor.getText().insert(8, "\n");
            assertEquals("1. First\n2. \n3. Second", a.editor.getText().toString());
            a.editor.setText("• Item");
            a.editor.setSelection(a.editor.length());
            a.editor.getText().append("\n");
            assertEquals("• Item\n• ", a.editor.getText().toString());
          });
    }
  }

  @Test
  public void enterReplacingSelectedTextContinuesListsAndRenumbersFollowingItems() {
    try (ActivityScenario<MessagingDesignCheckActivity> scenario = open("composer", false, 1f)) {
      scenario.onActivity(
          a -> {
            a.editor.setText("7. CustomTail");
            a.editor.setSelection(9, 13);
            a.editor.getText().replace(9, 13, "\n");
            assertEquals("7. Custom\n8. ", a.editor.getText().toString());
            assertEquals(a.editor.length(), a.editor.getSelectionStart());
            a.editor.setText("1. FirstTail\n2. Second");
            a.editor.setSelection(8, 12);
            a.editor.getText().replace(8, 12, "\n");
            assertEquals("1. First\n2. \n3. Second", a.editor.getText().toString());
            a.editor.setText("• ItemTail");
            a.editor.setSelection(6, 10);
            a.editor.getText().replace(6, 10, "\n");
            assertEquals("• Item\n• ", a.editor.getText().toString());
          });
    }
  }

  @Test
  public void removingAtAdjacentLinkBoundaryPreservesThePreviousLink() {
    try (ActivityScenario<MessagingDesignCheckActivity> scenario = open("composer", false, 1f)) {
      scenario.onActivity(
          a -> {
            a.editor.setText("FirstSecond");
            android.text.Editable text = a.editor.getText();
            android.text.style.URLSpan first = new android.text.style.URLSpan("https://example.com/first");
            android.text.style.URLSpan second = new android.text.style.URLSpan("https://example.com/second");
            text.setSpan(first, 0, 5, 33);
            text.setSpan(second, 5, 11, 33);
            a.editor.setSelection(5);
            assertEquals(1, org.telegram.ui.Components.composer.ComposerTextTools.removeLinks(a.editor));
            assertEquals(0, text.getSpanStart(first));
            assertEquals(-1, text.getSpanStart(second));
            assertEquals("FirstSecond", text.toString());
            a.editor.setSelection(5);
            assertEquals(1, org.telegram.ui.Components.composer.ComposerTextTools.removeLinks(a.editor));
            assertEquals(-1, text.getSpanStart(first));
          });
    }
  }

  @Test
  public void removeLinkPreservesWordsOtherLinksAndRichText() {
    try (ActivityScenario<MessagingDesignCheckActivity> scenario = open("composer", false, 1f)) {
      scenario.onActivity(
          a -> {
            a.editor.setText("December 15, 2026 and Website");
            android.text.Editable text = a.editor.getText();
            android.text.style.URLSpan
                link = new android.text.style.URLSpan("https://example.com/date"),
                other = new android.text.style.URLSpan("https://example.com");
            android.text.style.StyleSpan bold =
                new android.text.style.StyleSpan(android.graphics.Typeface.BOLD);
            text.setSpan(link, 0, 17, 33);
            text.setSpan(other, 22, 29, 33);
            text.setSpan(bold, 0, 17, 33);
            a.editor.setSelection(5);
            assertEquals(
                1, org.telegram.ui.Components.composer.ComposerTextTools.removeLinks(a.editor));
            assertEquals("December 15, 2026 and Website", text.toString());
            assertEquals(-1, text.getSpanStart(link));
            assertEquals(22, text.getSpanStart(other));
            assertEquals(0, text.getSpanStart(bold));
            a.editor.setSelection(18, 21);
            assertEquals(
                0, org.telegram.ui.Components.composer.ComposerTextTools.removeLinks(a.editor));
          });
    }
  }

  @Test
  public void publicationCardsAreReadableInBothThemesAndLargeText() {
    for (boolean dark : new boolean[] {false, true})
      try (ActivityScenario<MessagingDesignCheckActivity> scenario = open("history", dark, 1.4f)) {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        scenario.onActivity(
            a -> {
              assertTrue(hasText(a.history, "Scheduled For"));
              assertTrue(hasText(a.history, "4 min 0 sec late"));
              assertTrue(hasText(a.history, "23:34:00"));
              screenshot(a, dark ? "history-dark" : "history-light");
              a.history.filterButtons.get(2).performClick();
              assertTrue(hasText(a.history, "Needs Review"));
              assertFalse(hasText(a.history, "23:34:00"));
              clickText(a.history, "View Details");
              assertTrue(hasText(a.history, "Upload Started"));
              assertTrue(hasText(a.history, "previous upload was interrupted"));
            });
      }
  }

  private boolean hasText(android.view.View view, String text) {
    if (view instanceof android.widget.TextView
        && ((android.widget.TextView) view).getText().toString().contains(text)) return true;
    if (view instanceof android.view.ViewGroup) {
      android.view.ViewGroup group = (android.view.ViewGroup) view;
      for (int i = 0; i < group.getChildCount(); i++)
        if (hasText(group.getChildAt(i), text)) return true;
    }
    return false;
  }

  private boolean clickText(android.view.View view, String text) {
    if (view instanceof android.widget.TextView
        && ((android.widget.TextView) view).getText().toString().equals(text)) {
      view.performClick();
      return true;
    }
    if (view instanceof android.view.ViewGroup) {
      android.view.ViewGroup group = (android.view.ViewGroup) view;
      for (int i = 0; i < group.getChildCount(); i++)
        if (clickText(group.getChildAt(i), text)) return true;
    }
    return false;
  }

  @Test
  public void selectedScheduleTimeIsReadableAndKeepsManilaTime() {
    for (boolean dark : new boolean[] {false, true})
      try (ActivityScenario<MessagingDesignCheckActivity> scenario = open("schedule", dark, 1.4f)) {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        scenario.onActivity(
            a -> {
              assertEquals(
                  "23",
                  ((android.widget.TextView) a.schedulePicker.hour.getSelectedView())
                      .getText()
                      .toString());
              assertEquals(
                  "30",
                  ((android.widget.TextView) a.schedulePicker.minute.getSelectedView())
                      .getText()
                      .toString());
              assertTrue(a.schedulePicker.hour.getSelectedView().getHeight() > 0);
              for (android.widget.Spinner spinner :
                  new android.widget.Spinner[] {a.schedulePicker.hour, a.schedulePicker.minute}) {
                android.widget.TextView value = (android.widget.TextView) spinner.getSelectedView();
                assertTrue(
                    "Selected time must fit its visible drawing area",
                    value.getWidth() - value.getTotalPaddingLeft() - value.getTotalPaddingRight()
                        >= value.getPaint().measureText(value.getText().toString()));
              }
              assertTrue(a.schedulePicker.zoneLabel.getText().toString().contains("Asia/Manila"));
              java.util.Calendar selected =
                  java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Manila"));
              selected.setTimeInMillis(a.schedulePicker.selectedTime());
              assertEquals(23, selected.get(java.util.Calendar.HOUR_OF_DAY));
              assertEquals(30, selected.get(java.util.Calendar.MINUTE));
              screenshot(a, dark ? "schedule-dark" : "schedule-light");
            });
      }
  }

  @Test
  public void composerActionsAndSelectionsUseActualProductionSurface() {
    try (ActivityScenario<MessagingDesignCheckActivity> scenario = open("composer", false, 1f)) {
      InstrumentationRegistry.getInstrumentation().waitForIdleSync();
      scenario.onActivity(
          a -> {
            assertTrue(a.composer.post.getWidth() > a.composer.getWidth() * .25);
            assertEquals(a.composer.post.getTop(), a.composer.schedule.getTop());
            assertEquals(a.composer.schedule.getTop(), a.composer.save.getTop());
            assertTrue(Math.abs(a.composer.post.getWidth() - a.composer.save.getWidth()) <= 2);
            assertEquals("Post Now", a.composer.post.getText().toString());
            assertEquals("Save Draft", a.composer.save.getText().toString());
            assertTrue(
                a.composer.post.getHeight()
                    >= org.telegram.ui.Components.composer.MessagingUi.dp(a, 48));
            assertTrue(a.composer.myStory.isChecked());
            assertFalse(a.composer.xPost.isChecked());
            a.composer.post.performClick();
            a.composer.schedule.performClick();
            a.composer.save.performClick();
            a.composer.destinations.get(2).performClick();
            a.composer.audience.performClick();
            assertEquals(1, a.posted);
            assertEquals(1, a.scheduled);
            assertEquals(1, a.saved);
            assertEquals(2, a.selectedKind);
            assertEquals(1, a.composer.audience.getSelectedItemPosition());
            assertTrue(a.composer.destinations.get(2).subtitle.getText().toString().contains("2"));
            assertTrue(a.composer.post.getBottom() <= a.composer.getHeight());
          });
    }
  }

  @Test
  public void captureLightAndDarkComposerWithoutClippedPrimaryAction() {
    for (boolean dark : new boolean[] {false, true})
      try (ActivityScenario<MessagingDesignCheckActivity> scenario = open("composer", dark, 1f)) {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        scenario.onActivity(
            a -> {
              int[] root = new int[2], post = new int[2];
              a.composer.getLocationOnScreen(root);
              a.composer.post.getLocationOnScreen(post);
              assertTrue(post[1] >= root[1]);
              assertTrue(post[1] + a.composer.post.getHeight() <= root[1] + a.composer.getHeight());
              assertEquals(View.VISIBLE, a.composer.post.getVisibility());
              assertTrue(a.composer.destinations.get(0).getWidth() > 0);
              screenshot(a, dark ? "composer-dark" : "composer-light");
            });
      }
  }

  @Test
  public void contactsShowAvatarRowsAndIntegratedSearchInBothThemes() {
    for (boolean dark : new boolean[] {false, true})
      try (ActivityScenario<MessagingDesignCheckActivity> scenario = open("contacts", dark, 1f)) {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        scenario.onActivity(
            a -> {
              assertEquals(8, a.contacts.list.getAdapter().getCount());
              assertTrue(a.contacts.searchAction.getWidth() > 0);
              assertEquals("8", a.contacts.count.getText().toString());
              assertTrue(a.contacts.list.getChildCount() > 0);
              screenshot(a, dark ? "contacts-dark" : "contacts-light");
            });
      }
  }

  @Test
  public void tallComposerDoesNotStretchEmptyCaption() {
    try (ActivityScenario<MessagingDesignCheckActivity> scenario = open("composer", false, 1f)) {
      InstrumentationRegistry.getInstrumentation().waitForIdleSync();
      scenario.onActivity(a -> {
        int width = View.MeasureSpec.makeMeasureSpec(a.composer.getWidth(), View.MeasureSpec.EXACTLY);
        int height = View.MeasureSpec.makeMeasureSpec(
            org.telegram.ui.Components.composer.MessagingUi.dp(a, 1000), View.MeasureSpec.EXACTLY);
        a.composer.measure(width, height);
        int max = a.editor.getLineHeight() * 4 + a.editor.getPaddingTop() + a.editor.getPaddingBottom();
        assertTrue(a.editor.getMeasuredHeight() > 0);
        assertTrue(a.editor.getMeasuredHeight() <= max);
      });
    }
  }

  @Test
  public void largerTextKeepsAllDestinationsReachableAndPostVisible() {
    try (ActivityScenario<MessagingDesignCheckActivity> scenario = open("composer", true, 1.4f)) {
      InstrumentationRegistry.getInstrumentation().waitForIdleSync();
      scenario.onActivity(
          a -> {
            assertEquals(1.4f, a.composer.getResources().getConfiguration().fontScale, .01f);
            assertTrue(a.composer.destinations.get(0).getWidth() > 0);
            assertTrue(a.composer.destinations.get(2).getRight() <= a.composer.getWidth());
            assertTrue(
                a.composer.post.getHeight() >= 40 * a.getResources().getDisplayMetrics().density);
            for (android.widget.TextView button : new android.widget.TextView[] {
                a.composer.post, a.composer.schedule, a.composer.save}) {
              android.text.Layout layout = button.getLayout();
              assertNotNull(layout);
              assertTrue(layout.getLineCount() > 0);
              for (int line = 0; line < layout.getLineCount(); line++) {
                assertEquals(0, layout.getEllipsisCount(line));
              }
              assertTrue(layout.getHeight() <= button.getHeight() - button.getPaddingTop() - button.getPaddingBottom());
            }
            screenshot(a, "composer-large-text");
          });
    }
  }

  @Test
  public void lowerSettingsRemainReachableAboveTheFixedDock() {
    try (ActivityScenario<MessagingDesignCheckActivity> scenario = open("composer", true, 1.4f)) {
      InstrumentationRegistry.getInstrumentation().waitForIdleSync();
      scenario.onActivity(
          a -> {
            android.widget.ScrollView scroll = (android.widget.ScrollView) a.composer.getChildAt(0);
            scroll.setSmoothScrollingEnabled(false);
            assertTrue(scroll.canScrollVertically(1));
            scroll.fullScroll(View.FOCUS_DOWN);
          });
      InstrumentationRegistry.getInstrumentation().waitForIdleSync();
      scenario.onActivity(
          a -> {
            int[] toggle = new int[2], schedule = new int[2], root = new int[2];
            a.composer.xPost.getLocationOnScreen(toggle);
            a.composer.schedule.getLocationOnScreen(schedule);
            a.composer.getLocationOnScreen(root);
            assertTrue(toggle[1] >= root[1]);
            assertTrue(toggle[1] + a.composer.xPost.getHeight() <= schedule[1]);
            a.composer.xPost.performClick();
            assertTrue(a.composer.xPost.isChecked());
            screenshot(a, "composer-large-text-scrolled");
          });
    }
  }

  @Test
  public void xGlyphIncludesBothCrossingDiagonals() {
    android.content.Context context =
        InstrumentationRegistry.getInstrumentation().getTargetContext();
    org.telegram.ui.Components.composer.MessagingUi.Glyph glyph =
        new org.telegram.ui.Components.composer.MessagingUi.Glyph(
            context, "x", android.graphics.Color.WHITE, 24);
    Bitmap bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
    glyph.setBounds(0, 0, 96, 96);
    glyph.draw(new android.graphics.Canvas(bitmap));
    for (int[] point : new int[][] {{80, 16}, {16, 80}}) {
      int ink = 0;
      for (int y = point[1] - 3; y <= point[1] + 3; y++)
        for (int x = point[0] - 3; x <= point[0] + 3; x++)
          if (android.graphics.Color.alpha(bitmap.getPixel(x, y)) > 0) ink++;
      assertTrue("X must include both diagonals", ink > 4);
    }
    bitmap.recycle();
  }
}
