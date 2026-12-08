# Compiles a GLSL shader to SPIR-V with the NDK's glslc and writes it as a C array:
#   static const uint32_t <VAR>[] = { ... };
# Run as: cmake -DGLSLC=... -DINPUT=... -DOUTPUT=... -DVAR=... -P EmbedSpirv.cmake
# Replaces upstream's use of a host glslangValidator, which the NDK does not ship.
execute_process(COMMAND ${GLSLC} --target-env=vulkan1.0 -mfmt=num -o ${OUTPUT}.num ${INPUT}
                RESULT_VARIABLE _rc ERROR_VARIABLE _err)
if(NOT _rc EQUAL 0)
    message(FATAL_ERROR "glslc failed for ${INPUT}:\n${_err}")
endif()
file(READ ${OUTPUT}.num _words)
file(WRITE ${OUTPUT} "#pragma once\n#include <stdint.h>\nstatic const uint32_t ${VAR}[] = {\n${_words}};\n")
