package local.tapflow;

import static local.tapflow.Book.*;
import static local.tapflow.PickSession.Mode.*;

public final class PickChecks {
  public static void main(String[] args) {
    PickSession c = new PickSession();
    Step a = new Step(TAP, 10, 20, 10, 20, 80);
    Step b = new Step(SWIPE, 30, 40, 50, 60, 220);
    assert !c.listening() && !c.queue(a);
    c.select(SINGLE);
    assert c.listening() && c.queue(a);
    assert !c.listening() && !c.queue(b);
    assert c.start(a) && !c.start(a) && !c.queue(a);
    assert !c.complete(b, true) && c.complete(a, true) && !c.complete(a, true);
    assert !c.listening() && !c.busy();
    c.select(CONTINUOUS);
    for (int i = 0; i < 300; i++) {
      Step item = (i % 2 == 0 ? a : b);
      assert c.listening() && c.queue(item);
      assert !c.listening() && c.busy() && c.start(item);
      assert !c.queue(item) && !c.start(item);
      assert c.complete(item, true) && c.listening();
    }
    c.select(CONTINUOUS);
    assert !c.listening() && !c.queue(b);
    c.select(CONTINUOUS);
    assert c.queue(a);
    c.pause();
    assert !c.start(a) && !c.busy();
    c.select(CONTINUOUS);
    assert c.queue(a) && c.start(a);
    c.pause();
    assert c.complete(a, true) && !c.listening();
    c.select(CONTINUOUS);
    assert c.queue(a) && c.start(a) && c.complete(a, false);
    assert !c.listening() && !c.busy();
    c.select(CONTINUOUS);
    assert c.queue(b) && c.start(b) && !c.finish() && c.finishing();
    assert c.complete(b, true) && !c.listening() && !c.queue(a);
    PickSession stop = new PickSession();
    stop.select(SINGLE);
    assert stop.queue(a) && stop.finish() && !stop.start(a);
    System.out.println(
        "PASS: single, 300 continuous steps, duplicate guard, pause/resume, interruption, finish");
  }
}
