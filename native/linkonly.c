#ifdef LOG_STUB
int __android_log_write(int a,const char*b,const char*c){return 0;}
#else
void *mmap(void *a,unsigned long b,int c,int d,int e,long f){return 0;}
int prctl(int a,...){return 0;}
const char *getprogname(void){return 0;}
#endif

