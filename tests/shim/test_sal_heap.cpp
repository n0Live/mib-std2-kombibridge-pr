// Host test of shim/src/sal_heap.h: the SAL heap history and its report.
#include <cstdio>
#include <cstring>
#include "../../shim/src/sal_heap.h"

static int failed;
#define CHECK(what, cond) do { if (!(cond)) { failed++; std::printf("  FAIL %s (line %d)\n", what, __LINE__); } } while (0)

int main(){
  static sh_state h; std::memset(&h, 0, sizeof h);
  int mi[10];
  CHECK("first sample due at once", sh_due(&h, 5));
  for (unsigned i = 0; i < 70; i++) {
    for (int k = 0; k < 10; k++) mi[k] = (int)(k * 1000 + i);
    sh_sample s; sh_fill(&s, mi, 1000 + i * SH_STEP_MS, i * 300);
    sh_add(&h, &s);
  }
  CHECK("not due 1 s later", !sh_due(&h, h.last_ms + 1000));
  CHECK("due a step later", sh_due(&h, h.last_ms + SH_STEP_MS));
  CHECK("clock backwards: due", sh_due(&h, h.last_ms - 5));
  CHECK("fields", h.ring[0].arena == 64 && h.ring[0].uord == 7064 && h.ring[0].ford == 8064 && h.ring[0].hblkhd == 4064 && h.ring[0].keep == 9064);
  CHECK("peaks", h.peak_uord == 7069 && h.peak_arena == 69);
  sh_sample f; sh_fill(&f, mi, 777777, 21000);
  sh_failed(&h, &f, 21586, 12);
  static char out[8192];
  unsigned n = sh_format(&h, out, sizeof out);
  CHECK("length", n == std::strlen(out));
  CHECK("summary", std::strncmp(out, "samples=70 step_ms=10000 peak_used=7069 peak_arena=69 malloc_fails=1\n", 69) == 0);
  CHECK("failure line", std::strstr(out, "fail size=21586 errno=12 ms=777777 arena=69 used=7069") != 0);
  CHECK("newest first", std::strstr(out, "s ms=691000 ") != 0 && std::strstr(out, "s ms=691000 ") < std::strstr(out, "s ms=681000 "));
  CHECK("oldest kept is 64 back", std::strstr(out, "s ms=61000 ") != 0 && std::strstr(out, "s ms=51000 ") == 0);
  unsigned lines = 0; for (unsigned i = 0; i < n; i++) lines += out[i] == '\n';
  CHECK("2 + 64 lines", lines == 2 + SH_RING);
  char small[50]; unsigned m = sh_format(&h, small, sizeof small);
  CHECK("bounded", m == sizeof small - 1 && small[m] == 0);
  if (failed) { std::printf("sal_heap: %d FAILED\n", failed); return 1; }
  std::printf("sal_heap: all passed\n");
  return 0;
}
