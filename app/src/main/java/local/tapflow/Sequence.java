package local.tapflow;

/** Position in the immutable playback snapshot. Zero rounds means until stopped. */
final class Sequence {
  private final int size, rounds;
  int index = 0;
  long round = 1;

  Sequence(int size, int rounds) {
    if (size < 1 || rounds < 0) throw new IllegalArgumentException();
    this.size = size;
    this.rounds = rounds;
  }

  /** Only advance once the current wait or gesture has actually finished. */
  boolean advance() {
    if (index + 1 < size) {
      index++;
      return true;
    }
    if (rounds != 0 && round >= rounds) return false;
    index = 0;
    round++;
    return true;
  }
}
