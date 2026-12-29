package local.tapflow;

import static android.view.WindowManager.LayoutParams.*;
import static local.tapflow.Book.*;
import static local.tapflow.MainActivity.*;

import android.accessibilityservice.*;
import android.app.KeyguardManager;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.widget.*;

public class TapService extends AccessibilityService {
  static TapService live;
  private WindowManager wm;
  private WindowManager.LayoutParams lp;
  private LinearLayout bar;
  private TextView handle, go, stop;
  private View layer;
  private ProbeActivity probe;
  private TextView multi;
  private PickSession capture;
  private int armId;

  private Book book;
  private Plan plan;
  private int epoch, rotation;
  private Sequence seq;
  private boolean running, picking, registered;
  private final Handler queue = new Handler(Looper.getMainLooper());
  private final BroadcastReceiver off =
      new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
          close(null);
        }
      };

  @Override
  protected void onServiceConnected() {
    super.onServiceConnected();
    wm = getSystemService(WindowManager.class);
    live = this;
    if (!registered) {
      IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
      if (Build.VERSION.SDK_INT >= 33) registerReceiver(off, f, Context.RECEIVER_NOT_EXPORTED);
      else registerReceiver(off, f);
      registered = true;
    }
  }

  @Override
  public void onAccessibilityEvent(AccessibilityEvent e) {}

  @Override
  public void onInterrupt() {
    close(null);
  }

  private void detach() {
    close(null);
    if (live == this) live = null;
    if (registered) {
      unregisterReceiver(off);
      registered = false;
    }
  }

  @Override
  public boolean onUnbind(Intent i) {
    detach();
    return super.onUnbind(i);
  }

  @Override
  public void onDestroy() {
    detach();
    super.onDestroy();
  }

  @Override
  public void onConfigurationChanged(Configuration c) {
    super.onConfigurationChanged(c);
    if (bar != null && (running || (capture != null && (capture.listening() || capture.busy()))))
      close("屏幕配置变化，已停止");
  }

  private int d(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  private void say(String s) {
    Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
  }

  private void remove(View v) {
    if (v != null)
      try {
        wm.removeView(v);
      } catch (RuntimeException ignored) {
      }
  }

  void close(String reason) {
    ++epoch;
    running = false;
    picking = false;
    capture = null;
    ++armId;
    queue.removeCallbacksAndMessages(null);
    remove(layer);
    layer = null;
    probe = null;
    multi = null;
    remove(bar);
    bar = null;
    plan = null;
    book = null;
    if (reason != null) say(reason);
  }

  private boolean unlocked() {
    return getSystemService(PowerManager.class).isInteractive()
        && !getSystemService(KeyguardManager.class).isKeyguardLocked();
  }

  private TextView chip(String title, int width, int color, int bg) {
    TextView t = new TextView(this);
    t.setText(title);
    t.setTextSize(14);
    t.setTypeface(Typeface.DEFAULT_BOLD);
    t.setTextColor(color);
    t.setGravity(Gravity.CENTER);
    t.setBackground(shape(bg, d(12)));
    bar.addView(t, d(width), d(46));
    return t;
  }

  boolean openProbe(ProbeActivity target) {
    if (!open(true)) return false;
    probe = target;
    plan = new Plan("自检");
    return true;
  }

  void stopProbe(ProbeActivity target) {
    if (probe == target) close(null);
  }

  boolean open(boolean pick) {
    close(null);
    picking = pick;
    book = new Book(this);
    plan = book.current();
    bar = new LinearLayout(this);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    bar.setPadding(d(4), d(4), d(4), d(4));
    bar.setBackground(shape(INK, d(16)));
    bar.setElevation(d(5));
    handle = chip("⠿ 拖动", 70, WHITE, INK);
    go = chip(pick ? "单次" : "开始", pick ? 60 : 68, INK, 0xff84edc4);
    if (pick) {
      capture = new PickSession();
      multi = chip("连续", 62, WHITE, TEAL);
      multi.setOnClickListener(v -> selectMode(PickSession.Mode.CONTINUOUS));
    }
    stop = chip(pick ? "完成" : "退出", 62, WHITE, INK);
    lp =
        new WindowManager.LayoutParams(
            WRAP_CONTENT,
            WRAP_CONTENT,
            TYPE_ACCESSIBILITY_OVERLAY,
            FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT);
    lp.gravity = Gravity.TOP | Gravity.LEFT;
    lp.x = d(12);
    lp.y = d(66);
    handle.setOnTouchListener(
        new View.OnTouchListener() {
          int x, y;
          float sx, sy;

          public boolean onTouch(View v, MotionEvent e) {
            if (bar == null || (capture != null && capture.busy())) return true;
            if (e.getActionMasked() == 0) {
              x = lp.x;
              y = lp.y;
              sx = e.getRawX();
              sy = e.getRawY();
            }
            if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
              Point p = screen(TapService.this);
              lp.x = Math.max(0, Math.min(p.x - bar.getWidth(), x + (int) (e.getRawX() - sx)));
              lp.y =
                  Math.max(
                      0, Math.min(p.y - bar.getHeight() - d(54), y + (int) (e.getRawY() - sy)));
              try {
                wm.updateViewLayout(bar, lp);
              } catch (RuntimeException ex) {
                close("悬浮条不可用");
              }
            }
            return true;
          }
        });
    go.setOnClickListener(
        v -> {
          if (bar == null || running) return;
          if (picking) selectMode(PickSession.Mode.SINGLE);
          else begin();
        });
    // Stop as soon as a finger lands, even when the interval is zero.
    stop.setOnTouchListener(
        (v, e) -> {
          if (running && e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            close("已停止后续动作");
            return true;
          }
          return false;
        });
    stop.setOnClickListener(
        v -> {
          if (picking && capture != null) {
            if (capture.finish()) returnToEditor();
            else displayMode();
          } else close(running ? "已停止后续动作" : null);
        });
    try {
      wm.addView(bar, lp);
      return true;
    } catch (RuntimeException ex) {
      close("无法显示悬浮条，请检查无障碍服务");
      return false;
    }
  }

  private Rect bounds() {
    int[] pos = new int[2];
    bar.getLocationOnScreen(pos);
    return new Rect(pos[0], pos[1], pos[0] + bar.getWidth(), pos[1] + bar.getHeight());
  }

  private void returnToEditor() {
    ProbeActivity demo = probe;
    close(null);
    if (demo != null) {
      demo.finish();
      return;
    }
    if (!unlocked()) return;
    try {
      startActivity(
          new Intent(this, MainActivity.class)
              .addFlags(
                  Intent.FLAG_ACTIVITY_NEW_TASK
                      | Intent.FLAG_ACTIVITY_CLEAR_TOP
                      | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    } catch (RuntimeException ex) {
      say("已保存，请返回点序");
    }
  }

  private GestureDescription gestureFor(Step s) {
    Path path = new Path();
    path.moveTo(s.x, s.y);
    if (s.type == SWIPE) path.lineTo(s.u, s.v);
    else path.lineTo(s.x + (s.x == 0 ? 0.25f : -0.25f), s.y);
    GestureDescription.Builder builder = new GestureDescription.Builder();
    if (Build.VERSION.SDK_INT >= 30) builder.setDisplayId(wm.getDefaultDisplay().getDisplayId());
    return builder.addStroke(new GestureDescription.StrokeDescription(path, 0, s.ms)).build();
  }

  private void installLayer() {
    WindowManager.LayoutParams layerParams =
        new WindowManager.LayoutParams(
            MATCH_PARENT,
            MATCH_PARENT,
            TYPE_ACCESSIBILITY_OVERLAY,
            FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL | FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
    layerParams.windowAnimations = 0;
    layer = new View(this);
    layer.setBackgroundColor(0x2500b890);
    layer.setOnTouchListener(
        new View.OnTouchListener() {
          int x, y, version;
          boolean tracking, onBar;

          public boolean onTouch(View v, MotionEvent e) {
            if (v != layer || capture == null || !capture.listening()) return true;
            int u = Math.round(e.getRawX()), z = Math.round(e.getRawY());
            // The full-screen input window can sit above the toolbar on some devices.
            // Forward only toolbar touches to our own buttons, never to the gesture recorder.
            Rect toolbar = bounds();
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) onBar = toolbar.contains(u, z);
            if (onBar) {
              MotionEvent local = MotionEvent.obtain(e);
              local.offsetLocation(
                  e.getRawX() - e.getX() - toolbar.left, e.getRawY() - e.getY() - toolbar.top);
              try {
                bar.dispatchTouchEvent(local);
              } finally {
                local.recycle();
              }
              return true;
            }
            switch (e.getActionMasked()) {
              case MotionEvent.ACTION_DOWN:
                x = u;
                y = z;
                version = armId;
                tracking = !bounds().contains(x, y);
                break;
              case MotionEvent.ACTION_CANCEL:
              case MotionEvent.ACTION_POINTER_DOWN:
                tracking = false;
                break;
              case MotionEvent.ACTION_UP:
                if (!tracking || version != armId) return true;
                tracking = false;
                long elapsed = e.getEventTime() - e.getDownTime();
                if (elapsed > 10000) {
                  say("手势超过 10 秒，未执行");
                  return true;
                }
                int ms = (int) Math.max(90, elapsed);
                int type =
                    Math.hypot(u - x, z - y) > d(10)
                        ? SWIPE
                        : ms >= ViewConfiguration.getLongPressTimeout() ? HOLD : TAP;
                relay(new Step(type, x, y, u, z, ms));
                break;
            }
            return true;
          }
        });
    wm.addView(layer, layerParams);
  }

  private void selectMode(PickSession.Mode desired) {
    if (capture == null || capture.finishing()) return;
    if (capture.busy()) {
      if (desired == PickSession.Mode.CONTINUOUS) {
        capture.pause();
        displayMode();
      }
      return;
    }
    if (!unlocked()) {
      close(null);
      return;
    }
    if (plan.steps.size() >= MAX) {
      say("已满 300 步");
      return;
    }
    if (!plan.fits(screen(this))) {
      say("请恢复取点时的屏幕尺寸");
      return;
    }
    rotation = wm.getDefaultDisplay().getRotation();
    capture.select(desired);
    displayMode();
  }

  private void displayMode() {
    ++armId;
    boolean listen = capture.listening();
    boolean one = capture.mode() == PickSession.Mode.SINGLE;
    boolean many = capture.mode() == PickSession.Mode.CONTINUOUS;
    handle.setText(capture.busy() ? "执行中" : "⠿ " + plan.steps.size() + "步");
    go.setText(one ? "取消" : "单次");
    go.setEnabled(!capture.busy());
    go.setAlpha(capture.busy() ? 0.45f : 1f);
    multi.setText(many ? "暂停" : "连续");
    multi.setBackground(shape(many ? RED : TEAL, d(12)));
    multi.setEnabled(!capture.busy() || many);
    multi.setAlpha(multi.isEnabled() ? 1f : 0.45f);
    stop.setText(capture.finishing() ? "收尾中" : "完成");
    // Do not leave a transparent full-screen window over the target. Run all
    // removals outside dispatchTouchEvent and fail closed if detachment fails.
    int generation = armId;
    queue.post(
        () -> {
          if (generation != armId || capture == null) return;
          try {
            if (listen && layer == null) installLayer();
            if (!listen && layer != null) {
              View old = layer;
              wm.removeViewImmediate(old);
              if (old.isAttachedToWindow() || old.getParent() != null) {
                close("取点窗口未移除，已取消执行");
                return;
              }
              layer = null;
            }
          } catch (RuntimeException ex) {
            close("取点窗口切换失败，请重启点序无障碍服务");
          }
        });
  }

  private boolean screenReady(Point size) {
    return bar != null
        && bar.isShown()
        && bar.getWindowVisibility() == View.VISIBLE
        && unlocked()
        && rotation == wm.getDefaultDisplay().getRotation()
        && plan.fits(size)
        && screen(this).equals(size);
  }

  private void relay(Step s) {
    Point size = screen(this);
    if (!screenReady(size)) {
      close("屏幕状态变化，取点已停止");
      return;
    }
    if (!s.valid(size) || hitsBar(s)) {
      say("请避开屏幕边缘和悬浮条，重新取点");
      return;
    }
    PickSession session = capture;
    if (!session.queue(s)) return;
    displayMode();
    if (capture != session) return;
    // InputDispatcher updates its list of windows asynchronously. Only send
    // after the original ViewRoot is detached and a short settling interval.
    final View old = layer;
    final int token = armId;
    queue.postDelayed(
        () -> {
          if (capture != session || token != armId || !session.start(s)) return;
          if (layer != null
              || old == null
              || old.isAttachedToWindow()
              || old.getParent() != null
              || !screenReady(size)
              || hitsBar(s)) {
            close("取点窗口未退出或屏幕状态变化，本步未发送");
            return;
          }
          if (probe != null && !probe.expect(s)) {
            finishStep(session, s, size, false);
            return;
          }
          sendOnce(session, s, size);
        },
        110);
  }

  private void sendOnce(PickSession session, Step s, Point size) {
    Runnable timeout =
        () -> {
          if (session == capture) {
            if (probe != null) probe.result(s, false);
            close("手势超时，已停止取点，请检查页面");
          }
        };
    GestureResultCallback callback =
        new GestureResultCallback() {
          @Override
          public void onCompleted(GestureDescription g) {
            queue.removeCallbacks(timeout);
            // Leave the target unobstructed until the UP event has arrived.
            queue.postDelayed(() -> finishStep(session, s, size, true), probe == null ? 100 : 220);
          }

          @Override
          public void onCancelled(GestureDescription g) {
            queue.removeCallbacks(timeout);
            finishStep(session, s, size, false);
          }
        };
    queue.postDelayed(timeout, s.ms + 4000L);
    try {
      if (dispatchGesture(gestureFor(s), callback, queue)) return;
    } catch (RuntimeException ignored) {
    }
    queue.removeCallbacks(timeout);
    finishStep(session, s, size, false);
  }

  private void finishStep(PickSession session, Step s, Point size, boolean success) {
    if (capture != session) return;
    if (probe != null) success = probe.result(s, success);
    if (!session.complete(s, success)) return;
    if (success) {
      plan.steps.add(s);
      plan.updateSize(size);
      if (probe == null) book.save(this);
      if (plan.steps.size() >= MAX) {
        session.pause();
        say("已保存 300 步，已暂停取点");
      }
    } else if (probe == null) say("手势中断或被系统拒绝，本步未保存，取点已暂停");
    if (session.finishing()) {
      returnToEditor();
      return;
    }
    if (!screenReady(size)) {
      close("屏幕状态变化，已停止取点");
      return;
    }
    displayMode();
  }

  private boolean hitsBar(Step s) {
    if (s.type == WAIT) return false;
    Rect r = bounds();
    r.inset(-d(3), -d(3));
    int n = Math.max(1, Math.max(Math.abs(s.x - s.u), Math.abs(s.y - s.v)) / Math.max(1, d(2)));
    for (int i = 0; i <= n; i++)
      if (r.contains(s.x + (s.u - s.x) * i / n, s.y + (s.v - s.y) * i / n)) return true;
    return false;
  }

  private void begin() {
    Point size = screen(this);
    if (!plan.fits(size) || !unlocked()) {
      say("请解锁并恢复预设的屏幕尺寸");
      return;
    }
    if (plan.steps.isEmpty()) {
      close("没有动作");
      return;
    }
    int i = 0;
    for (Step s : plan.steps) {
      ++i;
      if (!s.valid(size)) {
        close("第 " + i + " 步无效");
        return;
      }
      if (hitsBar(s)) {
        say("悬浮条遮住第 " + i + " 步，请拖动左端移开");
        return;
      }
    }
    rotation = wm.getDefaultDisplay().getRotation();
    running = true;
    seq = new Sequence(plan.steps.size(), plan.loops);
    go.setEnabled(false);
    stop.setText("停止");
    stop.setBackground(shape(RED, d(12)));
    countdown(3);
  }

  private void countdown(int remaining) {
    if (!running) return;
    if (remaining == 0) {
      next();
      return;
    }
    go.setText(remaining + " 秒");
    queue.postDelayed(() -> countdown(remaining - 1), 1000);
  }

  private void next() {
    if (!running) return;
    if (!unlocked()
        || !bar.isShown()
        || bar.getWindowVisibility() != View.VISIBLE
        || !plan.fits(screen(this))
        || rotation != wm.getDefaultDisplay().getRotation()) {
      close("屏幕状态变化，已停止");
      return;
    }
    Step s = plan.steps.get(seq.index);
    handle.setText("第" + seq.round + "轮");
    go.setText((seq.index + 1) + "/" + plan.steps.size());
    if (s.type == WAIT) {
      queue.postDelayed(this::advance, s.ms);
      return;
    }
    if (hitsBar(s)) {
      close("悬浮条遮挡，已停止");
      return;
    }
    int token = epoch;
    Runnable timeout = () -> close("手势执行超时，已停止");
    try {
      GestureDescription gesture = gestureFor(s);
      queue.postDelayed(timeout, s.ms + 4000L);
      boolean sent =
          dispatchGesture(
              gesture,
              new GestureResultCallback() {
                @Override
                public void onCompleted(GestureDescription g) {
                  if (token == epoch && running) {
                    queue.removeCallbacks(timeout);
                    advance();
                  }
                }

                @Override
                public void onCancelled(GestureDescription g) {
                  if (token == epoch && running) close("手势被中断，已停止");
                }
              },
              queue);
      if (!sent) close("系统拒绝执行手势");
    } catch (RuntimeException ex) {
      close("手势不可用，已停止");
    }
  }

  private void advance() {
    if (!running) return;
    if (!seq.advance()) {
      close("已完成 " + seq.round + " 轮");
      return;
    }
    queue.postDelayed(this::next, plan.gap);
  }
}
