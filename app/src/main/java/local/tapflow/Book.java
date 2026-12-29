package local.tapflow;

import android.content.Context;
import android.graphics.Point;
import android.view.WindowManager;
import java.util.ArrayList;
import org.json.JSONArray;

final class Book {
  static final int TAP = 0, HOLD = 1, SWIPE = 2, WAIT = 3;
  static final String[] TYPES = {"点击", "长按", "滑动", "等待"};
  static final int MAX = 300;

  static Point screen(Context c) {
    Point p = new Point();
    c.getSystemService(WindowManager.class).getDefaultDisplay().getRealSize(p);
    return p;
  }

  static class Step {
    final int type, x, y, u, v, ms;

    Step(int t, int x, int y, int u, int v, int ms) {
      type = t;
      this.x = x;
      this.y = y;
      this.u = t == SWIPE ? u : x;
      this.v = t == SWIPE ? v : y;
      this.ms = ms;
    }

    String detail() {
      if (type == WAIT) return ms + " 毫秒";
      String s = x + ", " + y;
      if (type == SWIPE) s += "  →  " + u + ", " + v;
      return s + "   ·   " + ms + " ms";
    }

    boolean valid(Point p) {
      if (type == WAIT) return ms >= 1 && ms <= 3600000;
      return (type != SWIPE || x != u || y != v)
          && type >= 0
          && type <= SWIPE
          && x >= 0
          && y >= 0
          && u >= 0
          && v >= 0
          && x < p.x
          && u < p.x
          && y < p.y
          && v < p.y
          && ms >= 1
          && ms <= 10000;
    }

    JSONArray encode() {
      return new JSONArray().put(type).put(x).put(y).put(u).put(v).put(ms);
    }
  }

  static class Plan {
    String name;
    int loops = 1, gap = 500, w, h;
    final ArrayList<Step> steps = new ArrayList<>();

    Plan(String n) {
      name = n;
    }

    boolean fits(Point p) {
      return w == 0 || (w == p.x && h == p.y);
    }

    void updateSize(Point p) {
      for (Step s : steps)
        if (s.type != WAIT) {
          if (w == 0) {
            w = p.x;
            h = p.y;
          }
          return;
        }
      w = h = 0;
    }

    JSONArray encode() {
      JSONArray seq = new JSONArray();
      for (Step s : steps) seq.put(s.encode());
      return new JSONArray().put(name).put(loops).put(gap).put(w).put(h).put(seq);
    }
  }

  int index;
  final ArrayList<Plan> plans = new ArrayList<>();

  Plan current() {
    return plans.get(index);
  }

  Book(Context c) {
    try {
      JSONArray data = new JSONArray(c.getSharedPreferences("flows", 0).getString("book", "[0]"));
      index = data.getInt(0);
      for (int i = 1; i < data.length(); i++) {
        JSONArray a = data.getJSONArray(i);
        Plan p = new Plan(a.getString(0));
        p.loops = a.getInt(1);
        p.gap = a.getInt(2);
        p.w = a.getInt(3);
        p.h = a.getInt(4);
        JSONArray seq = a.getJSONArray(5);
        for (int j = 0; j < seq.length(); j++) {
          JSONArray s = seq.getJSONArray(j);
          p.steps.add(
              new Step(
                  s.getInt(0), s.getInt(1), s.getInt(2), s.getInt(3), s.getInt(4), s.getInt(5)));
        }
        plans.add(p);
      }
    } catch (Exception e) {
      android.util.Log.e("TapFlow", "读取预设失败", e);
    }
    if (plans.isEmpty()) plans.add(new Plan("我的预设"));
    if (index < 0 || index >= plans.size()) index = 0;
  }

  void save(Context c) {
    JSONArray a = new JSONArray().put(index);
    for (Plan p : plans) a.put(p.encode());
    c.getSharedPreferences("flows", 0).edit().putString("book", a.toString()).apply();
  }
}
