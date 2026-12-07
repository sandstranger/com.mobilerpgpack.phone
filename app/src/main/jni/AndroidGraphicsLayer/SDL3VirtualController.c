//
// Created by sandstranger on 27.12.2025.
//

#include <SDL3/SDL.h>

// Created and destroyed on a java background thread, the axes set from the UI thread (VirtualControllerJnaLayer.kt:
// never at the same time, its flags order them). The joystick is published with release/acquire all the same.
static SDL_Joystick *virtualController = nullptr;
static SDL_JoystickID virtualControllerID = 0;

// Returns an int (1: the controller is there): JNA reads a java 'boolean' result as a 32 bit int, and of a returned
// C 'bool' only the low byte is defined on arm64. 0 when SDL could not make it (its joystick subsystem not up yet,
// e.g. the stick touched while the engine is still starting): the java side tries again later.
__attribute__((used)) __attribute__((visibility("default")))
int createVirtualController(void) {
    if (__atomic_load_n(&virtualController, __ATOMIC_ACQUIRE) != nullptr) {
        return 1;
    }

    SDL_VirtualJoystickDesc desc;
    SDL_INIT_INTERFACE(&desc);

    desc.type = SDL_JOYSTICK_TYPE_GAMEPAD;
    desc.vendor_id = 0x045E;
    desc.product_id = 0x0B12;

    desc.naxes = 6;
    desc.nbuttons = 16;
    desc.nhats = 0;

    desc.button_mask = 0x7FFF;
    desc.axis_mask = 0x3F;
    desc.name = "Xbox Series X Controller";

    const SDL_JoystickID id = SDL_AttachVirtualJoystick(&desc);
    if (id == 0) {
        SDL_Log("SDL_AttachVirtualJoystick failed: %s", SDL_GetError());
        return 0;
    }

    SDL_Joystick *joystick = SDL_OpenJoystick(id);
    if (joystick == nullptr) {
        SDL_Log("SDL_OpenJoystick failed: %s", SDL_GetError());
        SDL_DetachVirtualJoystick(id);
        return 0;
    }

    virtualControllerID = id;
    __atomic_store_n(&virtualController, joystick, __ATOMIC_RELEASE);
    return 1;
}

__attribute__((used)) __attribute__((visibility("default")))
void setVirtualAxis(int axisX, float axisXValue,int axisY, float axisYValue) {
    SDL_Joystick *joystick = __atomic_load_n(&virtualController, __ATOMIC_ACQUIRE);
    if (joystick != nullptr) {
        const float axisMultiplier = 32767.0f;
        SDL_SetJoystickVirtualAxis(joystick, axisX, (Sint16) (axisXValue * axisMultiplier));
        SDL_SetJoystickVirtualAxis(joystick, axisY, (Sint16) (axisYValue * axisMultiplier));
    }
}

__attribute__((used)) __attribute__((visibility("default")))
void destroyVirtualController(void) {
    SDL_Joystick *joystick = __atomic_exchange_n(&virtualController, nullptr, __ATOMIC_ACQ_REL);
    if (joystick != nullptr) {
        // (after the engine closed its joysticks this handle is stale: SDL checks it, and the id, before use)
        SDL_CloseJoystick(joystick);
        SDL_DetachVirtualJoystick(virtualControllerID);
        virtualControllerID = 0;
    }
}
