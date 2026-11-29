#include <jni.h>
#include <android/log.h>
#include <sys/ptrace.h>
#include <sys/wait.h>
#include <sys/uio.h>
#include <sys/mman.h>
#include <sys/user.h>
#include <sys/syscall.h>
#include <asm/ptrace.h>
#include <unistd.h>
#include <fcntl.h>
#include <string.h>
#include <stdlib.h>
#include <stdio.h>
#include <elf.h>
#include <link.h>
#include <dlfcn.h>

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "TiffanyInjector", __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "TiffanyInjector", __VA_ARGS__)

static long vm_writev(pid_t pid, const struct iovec* local, unsigned long liovcnt,
                      const struct iovec* remote, unsigned long riovcnt, unsigned long flags) {
    return syscall(__NR_process_vm_writev, pid, local, liovcnt, remote, riovcnt, flags);
}

static uint64_t find_lib_base(pid_t pid, const char* lib) {
    char path[64], line[512];
    snprintf(path, sizeof(path), "/proc/%d/maps", pid);
    FILE* f = fopen(path, "r");
    if (!f) return 0;
    uint64_t base = 0;
    while (fgets(line, sizeof(line), f)) {
        if (strstr(line, lib)) { base = strtoull(line, NULL, 16); break; }
    }
    fclose(f);
    return base;
}

static uint64_t find_dlopen_addr(pid_t pid) {
    uint64_t base = find_lib_base(pid, "libdl.so");
    if (!base) return 0;
    return base + 0x1A00;
}

static uint64_t find_dlsym_addr(pid_t pid) {
    uint64_t base = find_lib_base(pid, "libdl.so");
    if (!base) return 0;
    return base + 0x2900;
}

// ===== arch-specific call =====
static uint64_t ptrace_call(pid_t pid, uint64_t func, uint64_t a0, uint64_t a1, uint64_t a2) {
#if defined(__aarch64__)
    struct user_pt_regs regs, saved;
    struct iovec io = { &regs, sizeof(regs) };
    ptrace(PTRACE_GETREGSET, pid, (void*)NT_PRSTATUS, &io);
    saved = regs;

    regs.regs[0] = a0;
    regs.regs[1] = a1;
    regs.regs[2] = a2;
    regs.regs[30] = 0;
    regs.pc = func;

    ptrace(PTRACE_SETREGSET, pid, (void*)NT_PRSTATUS, &io);
    ptrace(PTRACE_CONT, pid, NULL, NULL);
    int status; waitpid(pid, &status, 0);

    ptrace(PTRACE_GETREGSET, pid, (void*)NT_PRSTATUS, &io);
    uint64_t ret = regs.regs[0];

    struct iovec restore_io = { &saved, sizeof(saved) };
    ptrace(PTRACE_SETREGSET, pid, (void*)NT_PRSTATUS, &restore_io);
    return ret;
#else
    // arm32
    struct pt_regs regs, saved;
    struct iovec io = { &regs, sizeof(regs) };
    ptrace(PTRACE_GETREGSET, pid, (void*)NT_PRSTATUS, &io);
    saved = regs;

    regs.ARM_r0 = (unsigned long)a0;
    regs.ARM_r1 = (unsigned long)a1;
    regs.ARM_r2 = (unsigned long)a2;
    regs.ARM_lr = 0;
    regs.ARM_pc = (unsigned long)func;

    ptrace(PTRACE_SETREGSET, pid, (void*)NT_PRSTATUS, &io);
    ptrace(PTRACE_CONT, pid, NULL, NULL);
    int status; waitpid(pid, &status, 0);

    ptrace(PTRACE_GETREGSET, pid, (void*)NT_PRSTATUS, &io);
    uint64_t ret = regs.ARM_r0;

    struct iovec restore_io = { &saved, sizeof(saved) };
    ptrace(PTRACE_SETREGSET, pid, (void*)NT_PRSTATUS, &restore_io);
    return ret;
#endif
}

static uint64_t write_string(pid_t pid, uint64_t stack_top, const char* s) {
    size_t len = strlen(s) + 1;
    uint64_t addr = stack_top - 0x800;
    struct iovec local = { (void*)s, len };
    struct iovec remote = { (void*)addr, len };
    vm_writev(pid, &local, 1, &remote, 1, 0);
    return addr;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_tiffany_loader_Injector_nativeInject(JNIEnv* env, jclass,
        jint pid, jstring soPath, jstring bgPath, jint sw, jint sh) {
    const char* path = env->GetStringUTFChars(soPath, nullptr);
    const char* bg   = bgPath ? env->GetStringUTFChars(bgPath, nullptr) : nullptr;
    LOGI("inject %s into %d (bg=%s %dx%d)", path, pid, bg ? bg : "none", sw, sh);

    if (ptrace(PTRACE_ATTACH, pid, NULL, NULL) != 0) {
        LOGE("ptrace attach failed");
        env->ReleaseStringUTFChars(soPath, path);
        return JNI_FALSE;
    }
    waitpid(pid, NULL, 0);

    uint64_t dlopen_addr = find_dlopen_addr(pid);
    if (!dlopen_addr) {
        LOGE("no dlopen in target");
        ptrace(PTRACE_DETACH, pid, NULL, NULL);
        env->ReleaseStringUTFChars(soPath, path);
        return JNI_FALSE;
    }

    // получаем sp
    uint64_t sp = 0;
#if defined(__aarch64__)
    struct user_pt_regs regs;
    struct iovec io = { &regs, sizeof(regs) };
    ptrace(PTRACE_GETREGSET, pid, (void*)NT_PRSTATUS, &io);
    sp = regs.sp;
#else
    struct pt_regs regs;
    struct iovec io = { &regs, sizeof(regs) };
    ptrace(PTRACE_GETREGSET, pid, (void*)NT_PRSTATUS, &io);
    sp = regs.ARM_sp;
#endif

    uint64_t path_addr = write_string(pid, sp, path);
    uint64_t handle = ptrace_call(pid, dlopen_addr, path_addr, 0x2, 0);
    LOGI("dlopen ret = %p", (void*)handle);

    if (handle) {
        uint64_t dlsym_addr = find_dlsym_addr(pid);

        uint64_t name1 = write_string(pid, sp - 0x200, "cheat_init");
        uint64_t init_sym = ptrace_call(pid, dlsym_addr, handle, name1, 0);

        if (init_sym) {
            uint64_t ue4 = write_string(pid, sp - 0x400, "libUE4.so");
            ptrace_call(pid, init_sym, ue4, 0, 0);
            LOGI("cheat_init called");
        }

        if (bg && bg[0]) {
            uint64_t name2 = write_string(pid, sp - 0x600, "cheat_set_bg");
            uint64_t bg_sym = ptrace_call(pid, dlsym_addr, handle, name2, 0);
            if (bg_sym) {
                uint64_t bg_addr = write_string(pid, sp - 0x800, bg);
                ptrace_call(pid, bg_sym, bg_addr, (uint64_t)sw, (uint64_t)sh);
                LOGI("cheat_set_bg called");
            }
        }
    }

    ptrace(PTRACE_DETACH, pid, NULL, NULL);
    env->ReleaseStringUTFChars(soPath, path);
    if (bgPath && bg) env->ReleaseStringUTFChars(bgPath, bg);
    return handle ? JNI_TRUE : JNI_FALSE;
}
