#include <android/log.h>
#include <EGL/egl.h>
#include <GLES3/gl3.h>
#include <dlfcn.h>
#include <pthread.h>
#include <math.h>
#include <string.h>
#include <stdio.h>
#include <stdint.h>
#include <sys/mman.h>
#include "imgui/imgui.h"
#include "imgui/backends/imgui_impl_opengl3.h"

#define STB_IMAGE_IMPLEMENTATION
#include "stb_image.h"

#include "offsets.h"

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "TiffanyCheat", __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "TiffanyCheat", __VA_ARGS__)

static bool g_esp_players  = true;
static bool g_esp_items    = true;
static bool g_speed_crouch = true;
static bool g_long_arm     = true;

static bool   g_init   = false;
static GLuint g_bgTex  = 0;
static int    g_sw = 0, g_sh = 0;
static uint64_t g_ue4_base = 0;

static EGLBoolean (*orig_swap)(EGLDisplay, EGLSurface) = nullptr;

struct FVector { float X, Y, Z; };
struct FVector2D { float X, Y; };
template<typename T> struct TArray { T* Data; int Count; int Max; };

static inline void* ue4(uint64_t off) { return (void*)(g_ue4_base + off); }

static bool w2s(FVector w, FVector2D& out, float* m, int sw, int sh) {
    FVector v = {
        w.X*m[0] + w.Y*m[1] + w.Z*m[2]  + m[3],
        w.X*m[4] + w.Y*m[5] + w.Z*m[6]  + m[7],
        w.X*m[8] + w.Y*m[9] + w.Z*m[10] + m[11]
    };
    float cw = w.X*m[12] + w.Y*m[13] + w.Z*m[14] + m[15];
    if (cw < 0.01f) return false;
    out.X = (sw * 0.5f) + (v.X / cw) * (sw * 0.5f);
    out.Y = (sh * 0.5f) - (v.Y / cw) * (sh * 0.5f);
    return true;
}

static void apply_speed_crouch() {
    if (!g_ue4_base) return;
    auto world = *(void**)ue4(OFF::GWorld);
    if (!world) return;
    auto gi  = *(void**)((uint8_t*)world + OFF::LocalPlayers);
    if (!gi) return;
    auto lp  = *(void**)((uint8_t*)gi);
    if (!lp) return;
    auto pc  = *(void**)((uint8_t*)lp + OFF::PlayerController);
    if (!pc) return;
    auto pawn= *(void**)((uint8_t*)pc + OFF::AcknowledgedPawn);
    if (!pawn) return;
    auto cmc = *(void**)((uint8_t*)pawn + OFF::CharacterMovement);
    if (!cmc) return;

    float* crouch = (float*)((uint8_t*)cmc + OFF::MaxCrouchSpeed);
    *crouch = g_speed_crouch ? 900.0f : 300.0f;
}

static void apply_long_arm() {
    if (!g_ue4_base) return;
    auto world = *(void**)ue4(OFF::GWorld);
    if (!world) return;
    auto gi  = *(void**)((uint8_t*)world + OFF::LocalPlayers);
    if (!gi) return;
    auto lp  = *(void**)((uint8_t*)gi);
    if (!lp) return;
    auto pc  = *(void**)((uint8_t*)lp + OFF::PlayerController);
    if (!pc) return;
    float* interactDist = (float*)((uint8_t*)pc + 0x7A8);
    *interactDist = g_long_arm ? 3000.0f : 200.0f;
}

static void esp_tick() {
    if (!g_ue4_base || (!g_esp_players && !g_esp_items)) return;

    auto world = *(void**)ue4(OFF::GWorld);
    if (!world) return;
    auto level = *(void**)((uint8_t*)world + OFF::PersistentLevel);
    if (!level) return;
    auto actors = (TArray<void*>*)((uint8_t*)level + OFF::Actors);
    if (!actors || !actors->Data) return;

    auto gi = *(void**)((uint8_t*)world + OFF::LocalPlayers);
    if (!gi) return;
    auto lp = *(void**)((uint8_t*)gi);
    if (!lp) return;
    auto pc = *(void**)((uint8_t*)lp + OFF::PlayerController);
    if (!pc) return;
    auto camMgr = *(void**)((uint8_t*)pc + OFF::PlayerCamera);
    if (!camMgr) return;
    float* mat = (float*)((uint8_t*)camMgr + OFF::CameraCache + 0x10);

    auto me = *(void**)((uint8_t*)pc + OFF::AcknowledgedPawn);
    if (!me) return;
    auto myRoot = *(void**)((uint8_t*)me + OFF::RootComponent);
    if (!myRoot) return;
    FVector myPos = *(FVector*)((uint8_t*)myRoot + OFF::RelativeLocation);

    auto* dl = ImGui::GetBackgroundDrawList();

    for (int i = 0; i < actors->Count; i++) {
        void* a = actors->Data[i];
        if (!a || a == me) continue;

        auto root = *(void**)((uint8_t*)a + OFF::RootComponent);
        if (!root) continue;
        FVector pos = *(FVector*)((uint8_t*)root + OFF::RelativeLocation);

        float dx = pos.X - myPos.X, dy = pos.Y - myPos.Y, dz = pos.Z - myPos.Z;
        float dist = sqrtf(dx*dx + dy*dy + dz*dz);
        if (dist > 3000.0f) continue;

        FVector2D sc;
        if (!w2s(pos, sc, mat, g_sw, g_sh)) continue;

        bool isPlayer = dist < 500.0f && fabsf(pos.Z - myPos.Z) < 200.0f;
        bool isItem   = !isPlayer;

        if (isPlayer && g_esp_players) {
            dl->AddRect(ImVec2(sc.X - 20, sc.Y - 90), ImVec2(sc.X + 20, sc.Y),
                        IM_COL32(255, 60, 60, 255), 0, 0, 1.5f);
            char buf[32];
            snprintf(buf, sizeof(buf), "%.0fm", dist / 100.0f);
            dl->AddText(ImVec2(sc.X - 15, sc.Y - 110), IM_COL32(255, 60, 60, 255), buf);
        }
        if (isItem && g_esp_items) {
            dl->AddText(ImVec2(sc.X, sc.Y), IM_COL32(60, 255, 120, 255), "[item]");
        }
    }
}

extern "C" void cheat_set_bg(const char* png_path, int w, int h) {
    int x, y, n;
    unsigned char* data = stbi_load(png_path, &x, &y, &n, 4);
    if (data) {
        glGenTextures(1, &g_bgTex);
        glBindTexture(GL_TEXTURE_2D, g_bgTex);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, x, y, 0, GL_RGBA, GL_UNSIGNED_BYTE, data);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        stbi_image_free(data);
        LOGI("bg loaded %dx%d", x, y);
    } else {
        LOGE("bg load failed: %s", png_path);
    }
    g_sw = w; g_sh = h;
}

static void draw_menu() {
    if (!g_init) {
        IMGUI_CHECKVERSION();
        ImGui::CreateContext();
        ImGuiIO& io = ImGui::GetIO();
        io.DisplaySize = ImVec2((float)g_sw, (float)g_sh);
        ImGui_ImplOpenGL3_Init("#version 300 es");
        g_init = true;
    }

    ImGui_ImplOpenGL3_NewFrame();
    ImGui::NewFrame();

    ImGui::SetNextWindowPos(ImVec2(80, 120), ImGuiCond_FirstUseEver);
    ImGui::SetNextWindowSize(ImVec2(360, 520), ImGuiCond_FirstUseEver);
    ImGui::Begin("Tiffany | PUBG 4.7");

    if (g_bgTex) ImGui::Image((ImTextureID)(intptr_t)g_bgTex, ImVec2(340, 190));
    else         ImGui::Dummy(ImVec2(340, 190));

    ImGui::Spacing();
    ImGui::Checkbox("ESP — players", &g_esp_players);
    ImGui::Checkbox("ESP — items (30m)", &g_esp_items);
    ImGui::Checkbox("Speed crouch x3", &g_speed_crouch);
    ImGui::Checkbox("Long arm 30m", &g_long_arm);

    ImGui::Spacing();
    if (ImGui::Button("APPLY", ImVec2(340, 40))) {
        apply_speed_crouch();
        apply_long_arm();
        LOGI("apply esp=%d/%d speed=%d arm=%d",
             g_esp_players, g_esp_items, g_speed_crouch, g_long_arm);
    }

    ImGui::Separator();
    ImGui::Text("libUE4 base: %p", (void*)g_ue4_base);
    ImGui::Text("screen: %dx%d", g_sw, g_sh);
    ImGui::End();

    ImGui::Render();
    ImGui_ImplOpenGL3_RenderDrawData(ImGui::GetDrawData());
}

static EGLBoolean hooked_swap(EGLDisplay d, EGLSurface s) {
    if (g_speed_crouch) apply_speed_crouch();
    if (g_long_arm)     apply_long_arm();
    esp_tick();
    draw_menu();
    return orig_swap(d, s);
}

static void make_rwx(void* addr, size_t len) {
    uintptr_t page = (uintptr_t)addr & ~0xFFFULL;
    size_t size = ((uintptr_t)addr + len - page + 0xFFF) & ~0xFFFULL;
    mprotect((void*)page, size, PROT_READ | PROT_WRITE | PROT_EXEC);
}

static bool hook_egl_swap() {
    void* lib = dlopen("libEGL.so", RTLD_NOW);
    if (!lib) { LOGE("libEGL not found"); return false; }
    void* sym = dlsym(lib, "eglSwapBuffers");
    if (!sym) { LOGE("eglSwapBuffers not found"); return false; }

#if defined(__aarch64__)
    // ===== ARM64 =====
    uint8_t backup[16];
    memcpy(backup, sym, 16);

    uint8_t* tramp = (uint8_t*)mmap(nullptr, 64,
            PROT_READ | PROT_WRITE | PROT_EXEC,
            MAP_PRIVATE | MAP_ANONYMOUS, -1, 0);
    if (!tramp) { LOGE("mmap tramp failed"); return false; }

    memcpy(tramp, backup, 16);
    uint32_t insn_ldr_x16 = 0x58000050;
    uint32_t insn_br_x16  = 0xD61F0200;
    uint64_t back_addr    = (uint64_t)sym + 16;
    memcpy(tramp + 16, &insn_ldr_x16, 4);
    memcpy(tramp + 20, &insn_br_x16, 4);
    memcpy(tramp + 24, &back_addr, 8);

    orig_swap = (decltype(orig_swap))tramp;

    make_rwx(sym, 16);
    uint8_t patch[16] = { 0x50, 0x00, 0x00, 0x58,
                          0x00, 0x02, 0x1F, 0xD6 };
    uint64_t hook_addr = (uint64_t)hooked_swap;
    memcpy(patch + 8, &hook_addr, 8);
    memcpy(sym, patch, 16);
    __builtin___clear_cache((char*)sym, (char*)sym + 16);
    LOGI("eglSwapBuffers hooked (arm64)");
    return true;

#else
    // ===== ARM32 =====
    uint8_t backup[8];
    memcpy(backup, sym, 8);

    uint8_t* tramp = (uint8_t*)mmap(nullptr, 32,
            PROT_READ | PROT_WRITE | PROT_EXEC,
            MAP_PRIVATE | MAP_ANONYMOUS, -1, 0);
    if (!tramp) { LOGE("mmap tramp failed"); return false; }

    memcpy(tramp, backup, 8);
    uint32_t insn_ldr_pc = 0xE51FF004;
    uint32_t back_addr   = (uint32_t)sym + 8;
    memcpy(tramp + 8, &insn_ldr_pc, 4);
    memcpy(tramp + 12, &back_addr, 4);

    orig_swap = (decltype(orig_swap))tramp;

    make_rwx(sym, 8);
    uint8_t patch[8];
    uint32_t insn_patch = 0xE51FF004;
    uint32_t hook_addr  = (uint32_t)hooked_swap;
    memcpy(patch, &insn_patch, 4);
    memcpy(patch + 4, &hook_addr, 4);
    memcpy(sym, patch, 8);
    __builtin___clear_cache((char*)sym, (char*)sym + 8);
    LOGI("eglSwapBuffers hooked (arm32)");
    return true;
#endif
}

extern "C" void cheat_init(const char* ue4_name) {
    g_ue4_base = (uint64_t)dlopen(ue4_name, RTLD_NOW | RTLD_NOLOAD);
    if (!g_ue4_base) {
        FILE* f = fopen("/proc/self/maps", "r");
        if (f) {
            char line[512];
            while (fgets(line, sizeof(line), f)) {
                if (strstr(line, "libUE4.so")) { g_ue4_base = strtoull(line, NULL, 16); break; }
            }
            fclose(f);
        }
    }
    LOGI("cheat init, libUE4 base = %p", (void*)g_ue4_base);
    hook_egl_swap();
}
