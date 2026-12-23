package org.telegram.ui.Components.composer;

import android.text.Editable;
import android.text.TextWatcher;
import android.text.style.URLSpan;
import android.widget.EditText;
import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Plain, editable list markers and link-only removal. Never replaces the caption or other spans.
 */
public final class ComposerTextTools implements TextWatcher {
  private static final Pattern MARKER =
      Pattern.compile("^([ \\t]*)(?:(\\d{1,6})[.)]([ \\t]+)|([•*-])([ \\t]+))");
  private final EditText editor;
  private boolean changing;
  private int newline = -1;

  public ComposerTextTools(EditText editor) {
    this.editor = editor;
    editor.addTextChangedListener(this);
  }

  private static Matcher marker(CharSequence text) {
    return MARKER.matcher(text);
  }

  private static int lineStart(CharSequence text, int at) {
    while (at > 0 && text.charAt(at - 1) != '\n') at--;
    return at;
  }

  private static int lineEnd(CharSequence text, int at) {
    while (at < text.length() && text.charAt(at) != '\n') at++;
    return at;
  }

  public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

  public void onTextChanged(CharSequence s, int start, int before, int count) {
    if (!changing) newline = count == 1 && s.charAt(start) == '\n' ? start : -1;
  }

  public void afterTextChanged(Editable text) {
    if (changing || newline < 0) return;
    int at = newline;
    newline = -1;
    int begin = lineStart(text, at);
    Matcher m = marker(text.subSequence(begin, at));
    if (!m.find()) return;
    changing = true;
    try {
      if (text.subSequence(begin + m.end(), at).toString().trim().isEmpty()) {
        text.delete(begin, at);
        editor.setSelection(begin + 1);
        return;
      }
      String indent = m.group(1), prefix;
      int number = m.group(2) == null ? 0 : Integer.parseInt(m.group(2)) + 1;
      if (number > 999999) return;
      prefix = indent + (number == 0 ? m.group(4) + " " : number + ". ");
      text.insert(at + 1, prefix);
      int caret = at + 1 + prefix.length();
      if (number > 0) {
        int next = lineEnd(text, caret);
        while (next < text.length()) {
          int start = next + 1, end = lineEnd(text, start);
          Matcher following = marker(text.subSequence(start, end));
          if (!following.find()
              || following.group(2) == null
              || !indent.equals(following.group(1))
              || number >= 999999) break;
          String replacement = indent + (++number) + ". ";
          text.replace(start, start + following.end(), replacement);
          next = lineEnd(text, start + replacement.length());
        }
      }
      editor.setSelection(caret);
    } finally {
      changing = false;
    }
  }

  public void toggleList(boolean numbered) {
    Editable text = editor.getText();
    int from = Math.max(0, Math.min(editor.getSelectionStart(), editor.getSelectionEnd())),
        to = Math.max(from, Math.max(editor.getSelectionStart(), editor.getSelectionEnd()));
    int begin = lineStart(text, from),
        end = lineEnd(text, to > from && to > 0 && text.charAt(to - 1) == '\n' ? to - 1 : to);
    ArrayList<int[]> ranges = new ArrayList<>();
    boolean remove = true;
    int cursor = begin;
    while (cursor <= end) {
      int e = lineEnd(text, cursor);
      Matcher m = marker(text.subSequence(cursor, e));
      boolean match = m.find();
      ranges.add(new int[] {cursor, match ? m.end() : 0});
      if (!match || (m.group(2) != null) != numbered) remove = false;
      if (e >= end) break;
      cursor = e + 1;
    }
    int number = 1;
    if (numbered && begin > 0) {
      int priorEnd = begin - 1, priorStart = lineStart(text, priorEnd);
      Matcher prior = marker(text.subSequence(priorStart, priorEnd));
      if (prior.find() && prior.group(2) != null)
        number = Math.min(999999, Integer.parseInt(prior.group(2)) + 1);
    }
    changing = true;
    try {
      int delta = 0, firstDelta = 0;
      for (int i = ranges.size() - 1; i >= 0; i--) {
        int[] r = ranges.get(i);
        String prefix = remove ? "" : numbered ? (number + i) + ". " : "• ";
        text.replace(r[0], r[0] + r[1], prefix);
        delta += prefix.length() - r[1];
        if (i == 0) firstDelta = prefix.length() - r[1];
      }
      if (from == to)
        editor.setSelection(Math.max(begin, Math.min(text.length(), from + firstDelta)));
      else editor.setSelection(begin, Math.min(text.length(), end + delta));
    } finally {
      changing = false;
      newline = -1;
    }
  }

  public static URLSpan[] linksAtSelection(EditText editor) {
    Editable text = editor.getText();
    int start = Math.max(0, Math.min(editor.getSelectionStart(), editor.getSelectionEnd())),
        end = Math.max(start, Math.max(editor.getSelectionStart(), editor.getSelectionEnd()));
    ArrayList<URLSpan> result = new ArrayList<>();
    ArrayList<URLSpan> ending = new ArrayList<>();
    for (URLSpan span : text.getSpans(start, end, URLSpan.class)) {
      int a = text.getSpanStart(span), b = text.getSpanEnd(span);
      if (start == end) {
        if (a <= start && start < b) result.add(span);
        else if (a < start && start == b) ending.add(span);
      } else if (a < end && b > start) result.add(span);
    }
    // At a shared boundary prefer the link starting at the caret, while retaining
    // link removal at the end of a linked word when no other link starts there.
    if (start == end && result.isEmpty()) result.addAll(ending);
    return result.toArray(new URLSpan[0]);
  }

  public static int removeLinks(EditText editor) {
    URLSpan[] spans = linksAtSelection(editor);
    for (URLSpan span : spans) editor.getText().removeSpan(span);
    editor.invalidate();
    return spans.length;
  }
}
