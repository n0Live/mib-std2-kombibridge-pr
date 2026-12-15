// History of the SAL's heap (mallinfo), for the malloc failures in framesToMessage.
//
// Seen on the unit: malloc returned NULL for ordinary 20-30 KB cluster video frames after 25-45
// minutes of Android Auto, with more than 1 GB free in the system and the SAL's memlimit at 512 MB.
// Whether the heap grows (a leak) or only breaks into pieces (fragmentation) is what this shows:
// the ticker takes one sample every SH_STEP_MS into a ring of SH_RING (about ten minutes) and
// writes /dev/shmem/aa_heap; a malloc failure adds a sample of that moment and errno, and the whole
// history is also appended to /dev/shmem/aa_frame_guard.
//
// mallinfo() fields (struct mallinfo, ten ints): arena = bytes taken from the system, uordblks =
// in use, fordblks = free in the arena, ordblks = free blocks, hblkhd = big blocks mapped apart,
// keepcost = releasable at the top. Pure functions, no libc: also built by tests/shim/test_sal_heap.cpp.
#ifndef SAL_HEAP_H
#define SAL_HEAP_H

#define SH_RING    64u
#define SH_STEP_MS 10000u

struct sh_sample { unsigned ms, arena, ordblks, hblkhd, uord, ford, keep, frames; };
struct sh_state {
  struct sh_sample ring[SH_RING];
  unsigned n;                         // samples written into ring
  unsigned last_ms;                   // of the last sample (0 = none)
  unsigned peak_uord, peak_arena;
  struct sh_sample fail;              // the moment malloc failed (fail.ms 0 = never)
  unsigned fail_size, fail_errno, fails;
};

// mallinfo's ten ints -> one sample; frames = a counter to set the heap against (cluster frames)
static void sh_fill(struct sh_sample* s, const int* mi, unsigned now, unsigned frames){
  s->ms = now; s->arena = (unsigned)mi[0]; s->ordblks = (unsigned)mi[1]; s->hblkhd = (unsigned)mi[4];
  s->uord = (unsigned)mi[7]; s->ford = (unsigned)mi[8]; s->keep = (unsigned)mi[9]; s->frames = frames;
}

// 1 when a sample is due at now (the first at once); a clock running backwards counts as due
static int sh_due(const struct sh_state* h, unsigned now){
  return !h->last_ms || (int)(now - h->last_ms) >= (int)SH_STEP_MS || (int)(now - h->last_ms) < 0;
}

static void sh_add(struct sh_state* h, const struct sh_sample* s){
  h->ring[h->n % SH_RING] = *s;
  h->n++;
  h->last_ms = s->ms ? s->ms : 1u;
  if (s->uord > h->peak_uord) h->peak_uord = s->uord;
  if (s->arena > h->peak_arena) h->peak_arena = s->arena;
}

static void sh_failed(struct sh_state* h, const struct sh_sample* s, unsigned size, unsigned err){
  h->fail = *s; h->fail_size = size; h->fail_errno = err; h->fails++;
}

static char* sh_dec(char* o, char* end, unsigned v){
  char t[12]; int k = 0;
  do { t[k++] = (char)('0' + v % 10u); v /= 10u; } while (v);
  while (k-- && o < end) *o++ = t[k];
  return o;
}
static char* sh_str(char* o, char* end, const char* s){ while (*s && o < end) *o++ = *s++; return o; }
static char* sh_line(char* o, char* end, const char* tag, const struct sh_sample* s){
  o = sh_str(o, end, tag);
  o = sh_str(o, end, " ms=");      o = sh_dec(o, end, s->ms);
  o = sh_str(o, end, " arena=");   o = sh_dec(o, end, s->arena);
  o = sh_str(o, end, " used=");    o = sh_dec(o, end, s->uord);
  o = sh_str(o, end, " free=");    o = sh_dec(o, end, s->ford);
  o = sh_str(o, end, " freeblk="); o = sh_dec(o, end, s->ordblks);
  o = sh_str(o, end, " mapped=");  o = sh_dec(o, end, s->hblkhd);
  o = sh_str(o, end, " top=");     o = sh_dec(o, end, s->keep);
  o = sh_str(o, end, " frames=");  o = sh_dec(o, end, s->frames);
  return sh_str(o, end, "\n");
}

// The text of /dev/shmem/aa_heap: a summary line, the failure (if any), then the ring, newest first.
static unsigned sh_format(const struct sh_state* h, char* out, unsigned cap){
  if (!cap) return 0;
  char* o = out; char* end = out + cap - 1;
  unsigned n = h->n < SH_RING ? h->n : SH_RING;
  o = sh_str(o, end, "samples="); o = sh_dec(o, end, h->n);
  o = sh_str(o, end, " step_ms="); o = sh_dec(o, end, SH_STEP_MS);
  o = sh_str(o, end, " peak_used="); o = sh_dec(o, end, h->peak_uord);
  o = sh_str(o, end, " peak_arena="); o = sh_dec(o, end, h->peak_arena);
  o = sh_str(o, end, " malloc_fails="); o = sh_dec(o, end, h->fails);
  o = sh_str(o, end, "\n");
  if (h->fails) {
    o = sh_str(o, end, "fail size="); o = sh_dec(o, end, h->fail_size);
    o = sh_str(o, end, " errno="); o = sh_dec(o, end, h->fail_errno);
    o = sh_line(o, end, "", &h->fail);
  }
  for (unsigned k = 1; k <= n; k++) o = sh_line(o, end, "s", &h->ring[(h->n - k) % SH_RING]);
  *o = 0;
  return (unsigned)(o - out);
}

#endif
