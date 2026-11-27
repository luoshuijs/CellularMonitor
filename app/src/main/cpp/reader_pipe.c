#include <jni.h>
#include <pthread.h>
#include <signal.h>

JNIEXPORT jboolean JNICALL
Java_dev_cellularmonitor_core_root_ReaderSubscriber_blockBrokenPipeSignal(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    // This dedicated writer thread exits after the subscriber closes its pipe.
    sigset_t blocked;
    sigemptyset(&blocked);
    sigaddset(&blocked, SIGPIPE);
    return pthread_sigmask(SIG_BLOCK, &blocked, NULL) == 0;
}

