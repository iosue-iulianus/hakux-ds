#!/usr/bin/env bash
# Fetches the native core's third-party sources (CMake NC_DEPS) at the
# revisions android/README.md lists, for a build machine that has none
# (the fork's CI). Each is a shallow clone; adrenotools gets hakuX's KGSL
# context priority patch.
#
#   ds/ci/deps.sh <dir>
#
# nv2a_vsh_cpu: android/README.md names 561fe80, a revision found in neither
# Abaire's repository nor xemu's fork (Nov 27, 2026); 89315e8 (Abaire's) is
# used instead, and the core builds and runs with it.
set -euo pipefail
here=$(cd "$(dirname "$0")/../.." && pwd)
out=${1:?usage: deps.sh <dir>}
mkdir -p "$out"
out=$(cd "$out" && pwd)

fetch() { # dir url revision
  local dir=$1 url=$2 rev=$3
  if [ -d "$out/$dir/.git" ]; then
    return
  fi
  mkdir -p "$out/$dir"
  git -C "$out/$dir" init -q
  git -C "$out/$dir" remote add origin "$url"
  # a tag or branch: one commit; a short hash can't be fetched by name, so
  # the whole history
  if git -C "$out/$dir" fetch -q --depth 1 origin "$rev" 2>/dev/null; then
    git -C "$out/$dir" checkout -q FETCH_HEAD
  else
    git -C "$out/$dir" fetch -q origin
    git -C "$out/$dir" checkout -q "$rev"
  fi
  git -C "$out/$dir" submodule -q update --init --recursive --depth 1
}

fetch volk https://github.com/zeux/volk.git 1.4.304
fetch glslang https://github.com/KhronosGroup/glslang.git 16.1.0
fetch spirv_reflect https://github.com/KhronosGroup/SPIRV-Reflect.git vulkan-sdk-1.4.328.0
fetch vma https://github.com/GPUOpen-LibrariesAndSDKs/VulkanMemoryAllocator.git v3.3.0
fetch SDL3 https://github.com/libsdl-org/SDL.git release-3.4.18
fetch libslirp https://gitlab.freedesktop.org/slirp/libslirp.git 26be815b
fetch root/subprojects/nv2a_vsh_cpu https://github.com/Abaire/nv2a_vsh_cpu.git 89315e8
if [ ! -d "$out/adrenotools/.git" ]; then
  fetch adrenotools https://github.com/bylaws/libadrenotools.git 8fae8ce
  git -C "$out/adrenotools" apply "$here/tools/native/adrenotools-kgsl-context-priority.patch"
fi
for d in volk glslang spirv_reflect vma SDL3 libslirp root/subprojects/nv2a_vsh_cpu adrenotools; do
  echo "$d $(git -C "$out/$d" rev-parse --short HEAD)"
done
