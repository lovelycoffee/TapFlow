package local.tapflow;

import static local.tapflow.Book.*;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.Collections;

public class MainActivity extends Activity {
  static final int INK = 0xff132f34,
      TEAL = 0xff007565,
      MINT = 0xffd9f6ea,
      GRAY = 0xff536e71,
      WHITE = Color.WHITE,
      RED = 0xffbc393c,
      SOFT = 0xffe6eeeb;
  private Book book;
  private Plan plan;
  private LinearLayout body, footer;
  private ScrollView page;

  private int d(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  private void toast(String s) {
    Toast.makeText(this, s, Toast.LENGTH_LONG).show();
  }

  static GradientDrawable shape(int color, int radius) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(color);
    g.setCornerRadius(radius);
    return g;
  }

  private LinearLayout box(boolean row) {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(row ? 0 : 1);
    if (row) l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  private TextView text(String s, int sz, int color, boolean bold) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(sz);
    t.setTextColor(color);
    if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
    return t;
  }

  private void click(View v, int bg, int radius, Runnable r) {
    v.setBackground(
        new RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x33009988),
            shape(bg, d(radius)),
            shape(WHITE, d(radius))));
    v.setOnClickListener(b -> r.run());
  }

  private TextView btn(String s, int fg, int bg, Runnable r) {
    TextView b = text(s, 15, fg, true);
    b.setGravity(Gravity.CENTER);
    b.setMinHeight(d(48));
    b.setPadding(d(10), d(6), d(10), d(6));
    click(b, bg, 14, r);
    return b;
  }

  private void fill(LinearLayout row, View child) {
    row.addView(child, new LinearLayout.LayoutParams(0, -2, 1));
  }

  private void space(LinearLayout row, int n) {
    row.addView(new Space(this), d(n), d(n));
  }

  private void block(View v, int mt) {
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.topMargin = d(mt);
    body.addView(v, lp);
  }

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    LinearLayout root = box(false);
    page = new ScrollView(this);
    body = box(false);
    footer = box(false);
    page.addView(body, -1, -2);
    root.addView(page, new LinearLayout.LayoutParams(-1, 0, 1));
    root.addView(footer, -1, -2);
    body.setPadding(d(18), d(12), d(18), d(24));
    footer.setPadding(d(18), d(10), d(18), d(12));
    footer.setBackgroundColor(WHITE);
    footer.setElevation(d(6));
    if (Build.VERSION.SDK_INT >= 30) {
      getWindow().setDecorFitsSystemWindows(false);
      root.setOnApplyWindowInsetsListener(
          (v, in) -> {
            Insets z =
                in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(z.left, z.top, z.right, z.bottom);
            return in;
          });
    }
    setContentView(root);
  }

  @Override
  public void onResume() {
    super.onResume();
    if (TapService.live != null) TapService.live.close(null);
    book = new Book(this);
    plan = book.current();
    render();
  }

  private void save() {
    plan = book.current();
    plan.updateSize(screen(this));
    book.save(this);
    render();
  }

  private void render() {
    body.removeAllViews();
    footer.removeAllViews();
    LinearLayout head = box(true);
    fill(head, text("点序", 29, INK, true));
    boolean ready = TapService.live != null;
    head.addView(
        btn(
            ready ? "●  服务已连接" : "开启无障碍",
            ready ? TEAL : 0xff8b4a09,
            ready ? MINT : 0xffffebce,
            this::permission));
    space(head, 6);
    head.addView(btn("帮助", GRAY, SOFT, this::help));
    block(head, 0);
    block(
        btn(
            "取点自检  ·  检查屏幕是否收到点击",
            TEAL,
            MINT,
            () -> {
              if (TapService.live == null) permission();
              else startActivity(new Intent(this, ProbeActivity.class));
            }),
        10);
    LinearLayout card = box(false);
    card.setPadding(d(16), d(14), d(16), d(14));
    card.setBackground(shape(INK, d(22)));
    LinearLayout top = box(true);
    fill(top, text("当前预设   /   " + book.plans.size() + " 套", 13, 0xffade6d3, true));
    top.addView(btn("＋ 新建", WHITE, 0xff28474a, () -> name(true)));
    card.addView(top);
    LinearLayout title = box(true);
    TextView name = text(plan.name + "  ▾", 23, WHITE, true);
    name.setMaxLines(2);
    name.setEllipsize(TextUtils.TruncateAt.END);
    fill(title, name);
    title.setOnClickListener(v -> choose());
    title.addView(btn("管理", 0xffb6e2d8, 0xff28474a, this::manage));
    card.addView(title);
    space(card, 14);
    String loops = plan.loops == 0 ? "持续循环" : "循环 " + plan.loops + " 次";
    card.addView(btn(loops + "    ·    间隔 " + plan.gap + " ms    ›", INK, MINT, this::timing));
    block(card, 16);
    LinearLayout sub = box(true);
    fill(sub, text("动作序列  ·  " + plan.steps.size(), 19, INK, true));
    sub.addView(btn("＋ 手动添加", TEAL, SOFT, this::add));
    block(sub, 18);
    if (plan.steps.isEmpty()) {
      LinearLayout empty = box(false);
      empty.setPadding(d(18), d(24), d(18), d(24));
      empty.setBackground(shape(WHITE, d(20)));
      empty.addView(text("从第一个动作开始", 18, INK, true));
      space(empty, 10);
      empty.addView(
          text(
              "点下方「屏幕取点」，切换到目标页面。选「单次」或「连续」，在绿色区域做手势。松手后会实际操作下方应用。也可以手动输入坐标或添加等待。",
              15,
              GRAY,
              false));
      block(empty, 12);
    } else {
      for (int i = 0; i < plan.steps.size(); i++) {
        int n = i;
        Step a = plan.steps.get(n);
        LinearLayout row = box(true);
        row.setPadding(d(12), d(12), d(6), d(12));
        TextView tag = text(String.valueOf(n + 1), 14, TEAL, true);
        tag.setGravity(Gravity.CENTER);
        tag.setBackground(shape(MINT, d(12)));
        row.addView(tag, d(38), d(38));
        space(row, 12);
        LinearLayout col = box(false);
        col.addView(text(TYPES[a.type], 16, INK, true));
        col.addView(text(a.detail(), 13, GRAY, false));
        fill(row, col);
        row.addView(btn("•••", GRAY, WHITE, () -> actions(n)));
        click(row, WHITE, 18, () -> edit(n, a.type));
        block(row, 9);
      }
    }
    Point p = screen(this);
    block(
        text(
            plan.fits(p)
                ? "屏幕 " + p.x + " × " + p.y + " px   ·   修改自动保存在本机"
                : "请恢复预设屏幕尺寸：" + plan.w + " × " + plan.h + " px",
            13,
            plan.fits(p) ? GRAY : RED,
            false),
        16);
    LinearLayout row = box(true);
    fill(row, btn("屏幕取点", TEAL, MINT, () -> prepare(true)));
    space(row, 10);
    fill(row, btn("▶  准备运行", WHITE, TEAL, () -> prepare(false)));
    footer.addView(row);
  }

  private AlertDialog.Builder dialog(String s) {
    return new AlertDialog.Builder(this).setTitle(s).setNegativeButton("取消", null);
  }

  private void help() {
    dialog("使用说明")
        .setMessage(
            "1. 允许「点序 · 手势执行」无障碍服务。\n\n"
                + "2. 屏幕取点：拖动悬浮条左端避开目标。「单次」只取一步，「连续」自动接着取点。绿色出现后做手势，松手后会实际操作当前应用。等绿色重新出现再做下一步。按「暂停」可正常操作而不记录，按「完成」返回。\n\n"
                + "3. 点动作可改坐标和时长，点 ••• 可排序或删除。间隔会加在每两个步骤之间，包括跨轮和等待步骤。1000 ms = 1 秒。\n\n"
                + "4. 准备运行：切换到正确页面，按悬浮条「开始」，3 秒后执行。按「停止」或锁屏可中止后续动作。\n\n"
                + "按绝对坐标执行，不识别应用。请先单次测试，不要在支付、密码或其他敏感页面使用。")
        .setPositiveButton("知道了", null)
        .show();
  }

  private void permission() {
    dialog("无障碍服务")
        .setMessage(
            "点序需要无障碍权限来显示取点与停止控件，并在取点、自检和运行时模拟触屏。它可以在其他应用中执行操作，请仅在信任本应用时启用。不会读取窗口内容或联网。\n\n"
                + "在系统设置的已安装服务中找到「点序 · 手势执行」，可随时开启或关闭。")
        .setPositiveButton(
            "打开设置",
            (a, b) -> {
              try {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
              } catch (Exception e) {
                toast("请从系统设置进入无障碍服务");
              }
            })
        .show();
  }

  private void prepare(boolean pick) {
    if (!pick && plan.steps.isEmpty()) {
      toast("请先添加动作");
      return;
    }
    if (pick && full()) return;
    if (!plan.fits(screen(this))) {
      toast("请恢复取点时的屏幕方向和分辨率");
      return;
    }
    if (TapService.live == null) {
      permission();
      return;
    }
    String msg =
        pick
            ? "两种模式都会实际操作当前应用，请避开支付、登录等敏感页面。\n\n"
                + "单次：记录并执行一个手势。\n"
                + "连续：只需开启一次，可暂停。\n\n"
                + "切到目标页面后，在悬浮条选择模式。绿色亮起再做手势，松手后执行。等绿色重新出现再做下一步，按「完成」返回。"
            : "请切换到目标页面后再按悬浮条「开始」。拖动左端避开动作坐标。开始后请勿切换应用。\n\n"
                + (plan.loops == 0 ? "持续循环，需手动停止。" : "共执行 " + plan.loops + " 轮。")
                + " 按「停止」或锁屏可中止。";
    dialog(pick ? "屏幕取点" : "准备运行")
        .setMessage(msg)
        .setPositiveButton(
            "显示悬浮条",
            (a, b) -> {
              TapService s = TapService.live;
              if (s == null) {
                toast("服务已断开");
                return;
              }
              book.save(this);
              if (s.open(pick) && !moveTaskToBack(true)) s.close("请退出分屏后重试");
            })
        .show();
  }

  private void choose() {
    String[] names = new String[book.plans.size()];
    for (int i = 0; i < names.length; i++) names[i] = book.plans.get(i).name;
    dialog("切换预设")
        .setSingleChoiceItems(
            names,
            book.index,
            (a, i) -> {
              a.dismiss();
              book.index = i;
              save();
              page.scrollTo(0, 0);
            })
        .show();
  }

  private void manage() {
    dialog("管理预设")
        .setItems(
            new String[] {"切换预设", "重命名", "删除当前预设"},
            (a, i) -> {
              if (i == 0) choose();
              else if (i == 1) name(false);
              else
                dialog("删除「" + plan.name + "」？")
                    .setMessage("所有步骤都会被删除，无法撤销。")
                    .setPositiveButton(
                        "删除",
                        (q, k) -> {
                          book.plans.remove(book.index);
                          book.index = 0;
                          if (book.plans.isEmpty()) book.plans.add(new Plan("我的预设"));
                          save();
                        })
                    .show();
            })
        .show();
  }

  interface Check {
    boolean ok();
  }

  private void form(String title, LinearLayout fields, Check check) {
    ScrollView holder = new ScrollView(this);
    fields.setPadding(d(22), d(12), d(22), 0);
    holder.addView(fields);
    AlertDialog a = dialog(title).setView(holder).setPositiveButton("保存", null).create();
    a.show();
    a.getButton(-1)
        .setOnClickListener(
            v -> {
              if (check.ok()) {
                a.dismiss();
                save();
              }
            });
  }

  private void name(boolean fresh) {
    LinearLayout f = box(false);
    EditText e = new EditText(this);
    e.setSingleLine();
    e.setHint("预设名称");
    e.setFilters(new InputFilter[] {new InputFilter.LengthFilter(24)});
    if (!fresh) e.setText(plan.name);
    f.addView(e);
    form(
        fresh ? "新建预设" : "重命名",
        f,
        () -> {
          String n = e.getText().toString().trim();
          if (n.isEmpty()) {
            e.setError("请输入名称");
            return false;
          }
          for (Plan p : book.plans)
            if ((fresh || p != plan) && p.name.equals(n)) {
              e.setError("名称重复");
              return false;
            }
          if (fresh) {
            book.plans.add(new Plan(n));
            book.index = book.plans.size() - 1;
          } else plan.name = n;
          return true;
        });
  }

  private EditText number(LinearLayout f, String label, int val) {
    f.addView(text(label, 13, GRAY, true));
    EditText e = new EditText(this);
    e.setInputType(InputType.TYPE_CLASS_NUMBER);
    e.setText(String.valueOf(val));
    e.setSelectAllOnFocus(true);
    f.addView(e);
    return e;
  }

  private int val(EditText e) {
    try {
      return Integer.parseInt(e.getText().toString());
    } catch (Exception ex) {
      return -1;
    }
  }

  private void timing() {
    LinearLayout f = box(false);
    EditText l = number(f, "循环次数（0 为持续循环，最多 99999 次）", plan.loops),
        g = number(f, "动作间隔（0–600000 毫秒）", plan.gap);
    form(
        "循环与间隔",
        f,
        () -> {
          int a = val(l), b = val(g);
          if (a < 0 || a > 99999 || b < 0 || b > 600000) {
            toast("请输入范围内的整数");
            return false;
          }
          plan.loops = a;
          plan.gap = b;
          return true;
        });
  }

  private boolean full() {
    if (plan.steps.size() < MAX) return false;
    toast("每个预设最多 300 步");
    return true;
  }

  private void add() {
    if (!full()) dialog("添加动作").setItems(TYPES, (a, t) -> edit(-1, t)).show();
  }

  private void edit(int pos, int type) {
    Point p = screen(this);
    if (type != WAIT && !plan.fits(p)) {
      toast("请先恢复取点时的屏幕尺寸");
      return;
    }
    Step s =
        pos >= 0
            ? plan.steps.get(pos)
            : new Step(
                type, p.x / 2, p.y / 2, p.x / 2, p.y / 4, new int[] {70, 800, 400, 1000}[type]);
    LinearLayout f = box(false);
    EditText[] es = new EditText[4];
    int[] vals = {s.x, s.y, s.u, s.v};
    int count = type == WAIT ? 0 : type == SWIPE ? 4 : 2;
    for (int i = 0; i < count; i++)
      es[i] =
          number(
              f,
              (i < 2 ? "位置 " : "终点 ")
                  + (i % 2 == 0 ? "X（0–" + (p.x - 1) : "Y（0–" + (p.y - 1))
                  + "）",
              vals[i]);
    EditText ms = number(f, type == WAIT ? "等待时间（1–3600000 毫秒）" : "手势时长（1–10000 毫秒）", s.ms);
    form(
        (pos < 0 ? "添加" : "编辑") + TYPES[type],
        f,
        () -> {
          for (int i = 0; i < count; i++) vals[i] = val(es[i]);
          Step n = new Step(type, vals[0], vals[1], vals[2], vals[3], val(ms));
          if (!n.valid(p)) {
            toast("请检查坐标与时长范围");
            return false;
          }
          if (pos < 0) {
            plan.steps.add(n);
            page.post(() -> page.fullScroll(View.FOCUS_DOWN));
          } else plan.steps.set(pos, n);
          return true;
        });
  }

  private void actions(int i) {
    dialog("步骤 " + (i + 1))
        .setItems(
            new String[] {"编辑", "上移", "下移", "复制到下方", "删除"},
            (a, n) -> {
              if (n == 0) {
                edit(i, plan.steps.get(i).type);
                return;
              }
              if (n == 1 && i > 0) Collections.swap(plan.steps, i, i - 1);
              if (n == 2 && i + 1 < plan.steps.size()) Collections.swap(plan.steps, i, i + 1);
              if (n == 3 && !full()) plan.steps.add(i + 1, plan.steps.get(i));
              if (n == 4) plan.steps.remove(i);
              save();
            })
        .show();
  }
}
