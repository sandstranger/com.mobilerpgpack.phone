//
// Created by sandstranger on 08.11.2025.
//
#include "SDL3/SDL_mouse.h"

__attribute__((used)) __attribute__((visibility("default")))
float getMouseX() {
    float ret = 0;
    SDL_GetMouseState(&ret, NULL);
    return ret;
}

__attribute__((used)) __attribute__((visibility("default")))
float getMouseY() {
    float ret = 0;
    SDL_GetMouseState(NULL, &ret);
    return ret;
}

// Returns an int: JNA reads a java 'boolean' result (SDL3MouseIconHelper.isMouseShown) as a 32 bit int, and of a
// returned C 'bool' only the low byte is defined on arm64 - the cursor could be taken for shown while hidden.
__attribute__((used)) __attribute__((visibility("default")))
int isMouseShown() { return SDL_CursorVisible() ? 1 : 0; }
