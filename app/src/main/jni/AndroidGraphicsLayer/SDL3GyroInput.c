//
// Created by sandstranger on 04.01.2026.
//
#include <SDL3/SDL.h>
#include "SDL3/SDL_mouse_c.h"
#include "SDL3/SDL_mouse.h"

// nativeGyroMouse comes on the Android UI thread (the gyroscope's listener, GyroInput.kt), while the game's SDL
// thread reads and clears the same mouse state (SDL_GetRelativeMouseState: x_accu read, then zeroed) and owns the
// window list: changed from the UI thread, motions were lost or counted twice, and a window could be looked up
// while SDL made or destroyed it. The motion is only gathered here, and given to SDL on its own thread
// (SDL_RunOnMainThread: run at the game's next SDL_PumpEvents).
static SDL_SpinLock pendingLock;
static float pendingDx, pendingDy;          // under pendingLock
static SDL_AtomicInt applyQueued;           // a call to applyGyroMotion is queued
static SDL_AtomicU32 applyQueuedAtTicks;    // when (SDL drops what is queued when its events quit: queued again)

#define REQUEUE_AFTER_MS 250u

// SDL thread only
static SDL_WindowID windowId;
static SDL_Mouse *mouse;

static void SDLCALL applyGyroMotion(void *userdata) {
    (void) userdata;
    SDL_SetAtomicInt(&applyQueued, 0);

    SDL_LockSpinlock(&pendingLock);
    const float dx = pendingDx;
    const float dy = pendingDy;
    pendingDx = 0.0f;
    pendingDy = 0.0f;
    SDL_UnlockSpinlock(&pendingLock);

    if ((dx == 0.0f && dy == 0.0f) || !SDL_WasInit(SDL_INIT_VIDEO)) {
        return;
    }

    if (!mouse) {
        mouse = (SDL_Mouse *) SDL_GetMouseVoid();
    }

    // The engine may recreate its window: the cached id finds no window then, and the first one is taken again
    SDL_Window *window = windowId != 0 ? SDL_GetWindowFromID(windowId) : nullptr;
    if (!window) {
        windowId = 0;
        int count = 0;
        SDL_Window **windows = SDL_GetWindows(&count);
        if (windows != nullptr && count > 0 && windows[0] != nullptr) {
            window = windows[0];
            windowId = SDL_GetWindowID(window);
        }
        SDL_free(windows);
    }

    if (!window || !mouse) {
        return;
    }

    SDL_Event ev;
    SDL_zero(ev);
    ev.type = SDL_EVENT_MOUSE_MOTION;
    ev.motion.windowID = windowId;
    ev.motion.which = 0;
    ev.motion.state = 0;
    ev.motion.x = 0;
    ev.motion.y = 0;
    ev.motion.xrel = dx;
    ev.motion.yrel = dy;
    SDL_PushEvent(&ev);

    mouse->x_accu += dx;
    mouse->y_accu += dy;
    mouse->x += dx;
    mouse->y += dy;

    int w = 0, h = 0;
    SDL_GetWindowSize(window, &w, &h);
    if (mouse->x < 0) mouse->x = 0;
    if (mouse->y < 0) mouse->y = 0;
    if (mouse->x > w) mouse->x = w;
    if (mouse->y > h) mouse->y = h;
}

__attribute__((used)) __attribute__((visibility("default")))
void nativeGyroMouse(float dx, float dy) {
    if (dx == 0.0f && dy == 0.0f) {
        return;
    }

    SDL_LockSpinlock(&pendingLock);
    pendingDx += dx;
    pendingDy += dy;
    SDL_UnlockSpinlock(&pendingLock);

    // One call queued at a time (the sensor comes at 200 Hz, all of it is applied by that one call). Queued again
    // when the last one waits too long: SDL dropped it (its events quit and started again), or the game is just
    // slow - then the second call finds nothing to apply.
    const Uint32 now = (Uint32) SDL_GetTicks();
    if (SDL_CompareAndSwapAtomicInt(&applyQueued, 0, 1) ||
        now - SDL_GetAtomicU32(&applyQueuedAtTicks) > REQUEUE_AFTER_MS) {
        SDL_SetAtomicInt(&applyQueued, 1);
        SDL_SetAtomicU32(&applyQueuedAtTicks, now);
        if (!SDL_RunOnMainThread(applyGyroMotion, nullptr, false)) {
            SDL_SetAtomicInt(&applyQueued, 0);
        }
    }
}
