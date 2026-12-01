// The GEM menu's settings file (/tsd/var/aatokombi/settings, written by the jar's Settings class):
// "Group.NAME=value" lines, "#" comments. The libgal reads the densities and the Desktop Head
// Unit identity from it at every connection. Standalone (no libc), host-tested in tests/sdr.
#ifndef SETTINGS_FILE_H
#define SETTINGS_FILE_H

// The number after "name=" at the start of a line of text; def when absent or not a number.
static unsigned sf_get(const char* text,const char* name,unsigned def){
  const char* p=text;
  while(p && *p){
    while(*p==' '||*p=='\t'||*p=='\r'||*p=='\n') p++;
    const char* q=p; const char* w=name;
    while(*w && *q==*w){ q++; w++; }
    if(!*w){
      while(*q==' ') q++;
      if(*q=='='){
        q++; while(*q==' ') q++;
        if(*q>='0' && *q<='9'){ unsigned v=0; while(*q>='0' && *q<='9'){ v=v*10+(unsigned)(*q-'0'); q++; } return v; }
      }
    }
    while(*p && *p!='\n') p++;
  }
  return def;
}

#endif
