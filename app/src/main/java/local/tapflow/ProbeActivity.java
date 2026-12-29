package local.tapflow;

import static local.tapflow.MainActivity.*;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Exercises the same overlay and dispatch path as recording, without editing a preset. */
public final class ProbeActivity extends Activity {
  private TextView pad, status;
  private Book.Step expected;
  private boolean down, up;
  private int count;

  private int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  private TextView label(String text, int size, int color) {
    TextView view = new TextView(this);
    view.setText(text);
    view.setTextSize(size);
    view.setTextColor(color);
    view.setGravity(Gravity.CENTER);
    view.setPadding(dp(12), dp(10), dp(12), dp(10));
    return view;
  }

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    LinearLayout pane = new LinearLayout(this);
    pane.setOrientation(LinearLayout.VERTICAL);
    pane.setPadding(dp(18), dp(38), dp(18), dp(38));
    TextView title = label("取点自检", 22, INK);
    title.setTypeface(Typeface.DEFAULT_BOLD);
    pane.addView(title);
    pane.addView(label("", 10, GRAY), -1, dp(79));
    pane.addView(label("在悬浮条选「单次」或「连续」。绿色亮起后，点下方测试区并松手。按「完成」返回，不会修改预设。", 15, GRAY));
    pad = label("测试区\n已收到 0 次", 21, Color.WHITE);
    pad.setTypeface(Typeface.DEFAULT_BOLD);
    pad.setBackground(shape(TEAL, dp(24)));
    pane.addView(pad, new LinearLayout.LayoutParams(-1, 0, 1));
    status = label("等待测试 · 请勿快速连点", 15, GRAY);
    status.setMinHeight(dp(88));
    pane.addView(status);
    setContentView(pane);
    pad.setOnTouchListener(
        (v, e) -> {
          if (expected == null) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) notice("这是直接触摸。请先选取点模式，等绿色出现。", GRAY);
            return true;
          }
          switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
              down = near(e, expected.x, expected.y);
              break;
            case MotionEvent.ACTION_UP:
              up = down && near(e, expected.u, expected.v);
              break;
            case MotionEvent.ACTION_CANCEL:
              down = false;
              break;
          }
          return true;
        });
  }

  private boolean near(MotionEvent e, int x, int y) {
    return Math.hypot(e.getRawX() - x, e.getRawY() - y) <= dp(5);
  }

  private void notice(String msg, int color) {
    status.setTextColor(color);
    status.setText(msg);
  }

  @Override
  protected void onResume() {
    super.onResume();
    TapService service = TapService.live;
    if (service == null || !service.openProbe(this)) notice("无法启动，请返回检查无障碍服务。", RED);
  }

  @Override
  protected void onPause() {
    if (TapService.live != null) TapService.live.stopProbe(this);
    expected = null;
    super.onPause();
  }

  boolean expect(Book.Step step) {
    int[] p = new int[2];
    pad.getLocationOnScreen(p);
    Rect r = new Rect(p[0], p[1], p[0] + pad.getWidth(), p[1] + pad.getHeight());
    if (!hasWindowFocus() || !r.contains(step.x, step.y) || !r.contains(step.u, step.v)) {
      notice("本次未发送。请重新选择取点模式，在测试区内操作。", RED);
      return false;
    }
    expected = step;
    down = up = false;
    notice("正在检查触摸事件…", GRAY);
    return true;
  }

  boolean result(Book.Step step, boolean completed) {
    if (step != expected) return false;
    expected = null;
    if (!completed) {
      notice("系统未完成手势。请重新开关点序无障碍服务后重试。", RED);
      return false;
    }
    if (!down || !up) {
      notice(down ? "仅收到按下，未收到松手。请停止其他连点器后重试。" : "系统返回完成，但测试区未收到触摸。", RED);
      return false;
    }
    pad.setText("已收到 " + (++count) + " 次\n" + Book.TYPES[step.type] + " · " + step.ms + " ms");
    notice("通过：下层测试区收到按下和松手。", TEAL);
    return true;
  }
}
