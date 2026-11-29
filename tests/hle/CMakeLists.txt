cmake_minimum_required(VERSION 3.20)
project(hle_host_tests C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)
get_filename_component(REPO_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/../.." ABSOLUTE)
set(NC_DEPS "D:/tools/native-deps" CACHE PATH "native core third-party sources")

add_compile_definitions(HLE_HOST_TEST=1)
include_directories(${REPO_ROOT} ${NC_DEPS}/root ${CMAKE_CURRENT_SOURCE_DIR})
if(NOT MSVC)
  # -Wno-missing-field-initializers: the tests fill structs positionally and
  # leave later members zero (well defined in C); GCC on Linux flags it
  add_compile_options(-Wall -Wextra -Werror -Wno-unused-parameter
                      -Wno-unused-function -Wno-missing-field-initializers)
endif()

enable_testing()

# Pure modules under test. P1a appends to this list.
set(HLE_PURE_SOURCES
  ${REPO_ROOT}/hw/xbox/hle/core/xbe.c
  ${REPO_ROOT}/hw/xbox/hle/tex/xdk_res.c
  ${REPO_ROOT}/hw/xbox/hle/front/ring.c
  ${REPO_ROOT}/hw/xbox/hle/front/arena.c
  ${REPO_ROOT}/hw/xbox/hle/mem/pageuse.c
  ${REPO_ROOT}/hw/xbox/hle/tex/xg_swizzle.c
  ${REPO_ROOT}/hw/xbox/hle/shader/ff_gen.c
  ${REPO_ROOT}/hw/xbox/hle/shader/ffhw.c
  ${REPO_ROOT}/hw/xbox/hle/shader/vsh.c
  ${REPO_ROOT}/hw/xbox/hle/shader/psh.c
  ${REPO_ROOT}/hw/xbox/hle/pb/pusher.c
  ${REPO_ROOT}/native/core/cheats.c
  ${REPO_ROOT}/native/ds/ds_frame.c
  ${NC_DEPS}/root/subprojects/nv2a_vsh_cpu/src/nv2a_vsh_disassembler.c
)
add_library(hle_pure STATIC ${HLE_PURE_SOURCES})
# the C maths library (fminf, fmaxf ...): its own on Linux, part of the C
# runtime on Windows
find_library(HLE_LIBM m)
if(HLE_LIBM)
  target_link_libraries(hle_pure PUBLIC ${HLE_LIBM})
endif()

function(hle_test name)
  add_executable(${name} ${name}.c)
  target_link_libraries(${name} hle_pure)
  add_test(NAME ${name} COMMAND ${name})
endfunction()

hle_test(test_xbe)
hle_test(test_image)
hle_test(test_xdk_res)
hle_test(test_ring)
hle_test(test_arena)
hle_test(test_pageuse)
hle_test(test_pusher)
hle_test(test_xg_swizzle)
hle_test(test_ffgen)
hle_test(test_vsh)
hle_test(test_ffhw)
hle_test(test_psh)
hle_test(test_apu_hrtf)
hle_test(test_cheats)
hle_test(test_ds_frame)
hle_test(test_vkcompat)
# hakuX DS's press queue and RAM hook (native/ds/ds.c): the frame count is the
# test's own (hle_back_swap_count), so ds.c is built into the test alone
find_package(Threads REQUIRED)
add_executable(test_ds test_ds.c ${REPO_ROOT}/native/ds/ds.c)
target_link_libraries(test_ds Threads::Threads)
add_test(NAME test_ds COMMAND test_ds)
# The heap fix (native/core/vm.c nc_vm_settle) on vm.c itself: the Android
# system properties stubbed (tests/hle/android), the AHB and the log the test's
add_executable(test_vm_settle test_vm_settle.c ${REPO_ROOT}/native/core/vm.c)
target_include_directories(test_vm_settle PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/android)
target_compile_definitions(test_vm_settle PRIVATE _GNU_SOURCE)
target_link_libraries(test_vm_settle ${CMAKE_DL_LIBS})
add_test(NAME test_vm_settle COMMAND test_vm_settle)
# vk/compat_map.h: the Khronos headers alone (SDL3's copy)
target_include_directories(test_vkcompat PRIVATE ${NC_DEPS}/SDL3/src/video/khronos)
target_compile_definitions(test_vkcompat PRIVATE VK_NO_PROTOTYPES)

# The shader generators live in the local tools/ (not versioned).
if(EXISTS ${REPO_ROOT}/tools/hle/scan/hle_vshgen.c)
  add_executable(hle_vshgen ${REPO_ROOT}/tools/hle/scan/hle_vshgen.c)
  target_link_libraries(hle_vshgen hle_pure)
  add_executable(hle_pshgen ${REPO_ROOT}/tools/hle/scan/hle_pshgen.c)
  target_link_libraries(hle_pshgen hle_pure)
endif()
