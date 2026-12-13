typedef void (*Loaded)(const char *, void *);
extern int __android_log_write(int, const char *, const char *);
extern const char *getprogname(void);
extern void *mmap(void *, unsigned long, int, int, int, long);
extern int prctl(int, ...);
// A single non-executable status page survives log rotation and disappears on exit.
static void *status_page;
static void mark(const char *label){
    if (status_page && status_page != (void *)-1)
        prctl(0x53564d41, 0UL, status_page, 4096UL, label);
}
static int same(const char *a,const char *b){
    if (!a || !b) return 0;
    while (*a && *a==*b) { a++; b++; }
    return *a==*b;
}
static void loaded(const char *path,void *handle){
    if (!path || !handle) return;
    const char *base=path;
    for (;*path;path++) if (*path=='/') base=path+1;
    if (same(base,"libapp_launcher.so")) {
        mark("CherryGlass-Rust-loaded");
        __android_log_write(4,"CherryGlass","Rust launcher library loaded");
    }
}
__attribute__((visibility("default"))) Loaded native_init(const void *api){
    if (!api) return 0;
    // Early initialization may still report the parent process name.
    // Only observe the launcher library by its exact basename.
    const char *name=getprogname();
    if (same(name,"com.android.systemui")) return 0;
    status_page=mmap(0,4096,0,0x22,-1,0);
    mark("CherryGlass-init");
    __android_log_write(4,"CherryGlass",name ? name : "native_init");
    return loaded;
}


