package local.tapflow;

/** Exactly one physical gesture can be pending. Never capture our own replay. */
final class PickSession {
  enum Mode {
    OFF,
    SINGLE,
    CONTINUOUS
  }

  private Mode mode = Mode.OFF;
  private Book.Step pending;
  private boolean sent;
  private boolean finishing;

  Mode mode() {
    return mode;
  }

  boolean busy() {
    return pending != null;
  }

  boolean listening() {
    return mode != Mode.OFF && !busy() && !finishing;
  }

  boolean finishing() {
    return finishing;
  }

  void select(Mode requested) {
    if (!busy() && !finishing) mode = mode == requested ? Mode.OFF : requested;
  }

  boolean queue(Book.Step s) {
    if (!listening() || s == null) return false;
    pending = s;
    if (mode == Mode.SINGLE) mode = Mode.OFF;
    return true;
  }

  boolean start(Book.Step s) {
    if (s == null || s != pending || sent || finishing) return false;
    sent = true;
    return true;
  }

  boolean complete(Book.Step s, boolean ok) {
    if (s == null || pending != s || !sent) return false;
    pending = null;
    sent = false;
    if (!ok) mode = Mode.OFF;
    return true;
  }

  void pause() {
    mode = Mode.OFF;
    if (!sent) pending = null;
  }

  // Do not switch to the editor while a gesture is still being delivered.
  boolean finish() {
    pause();
    finishing = true;
    return !sent;
  }
}
