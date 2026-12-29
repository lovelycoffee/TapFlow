package local.tapflow;

import static local.tapflow.Book.*;

import android.graphics.Point;

public final class Checks {
  public static void main(String[] args) {
    for (int size : new int[] {1, 2, 7, 300}) {
      for (int loops : new int[] {1, 2, 5, 0}) {
        Sequence s = new Sequence(size, loops);
        int limit = loops == 0 ? 100000 : size * loops;
        for (int i = 0; i < limit; i++) {
          assert s.index == i % size;
          assert s.round == 1 + i / size;
          boolean next = s.advance();
          assert next == (loops == 0 || i + 1 < limit);
        }
      }
    }
    Sequence last = new Sequence(1, 99999);
    while (last.advance()) {}
    assert last.round == 99999;
    Point p = new Point(1080, 2400);
    assert new Step(TAP, 0, 0, 0, 0, 60).valid(p);
    assert new Step(HOLD, 1079, 2399, 0, 0, 10000).valid(p);
    assert !new Step(TAP, 1080, 0, 0, 0, 60).valid(p);
    assert !new Step(TAP, 10, -1, 0, 0, 60).valid(p);
    assert !new Step(SWIPE, 10, 20, 0, 2400, 300).valid(p);
    assert !new Step(SWIPE, 10, 20, 10, 20, 300).valid(p);
    assert new Step(SWIPE, 10, 20, 10, 30, 300).valid(p);
    assert !new Step(HOLD, 10, 20, 0, 0, 10001).valid(p);
    assert new Step(WAIT, 0, 0, 0, 0, 3600000).valid(p);
    assert !new Step(WAIT, 0, 0, 0, 0, 0).valid(p);
    Plan a = new Plan("test");
    a.steps.add(new Step(TAP, 50, 50, 0, 0, 60));
    a.updateSize(p);
    assert a.fits(p) && !a.fits(new Point(2400, 1080));
    a.steps.clear();
    a.updateSize(p);
    assert a.fits(new Point(2400, 1080));
    System.out.println("PASS: finite/infinite loops, step order, bounds, durations, screen lock");
  }
}
