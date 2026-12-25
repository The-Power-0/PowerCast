add_library(pc_aubio STATIC
    src/fvec.c src/utils/log.c src/nn/nn.c src/onset/drums.c)
target_include_directories(pc_aubio PUBLIC src PRIVATE .)
target_compile_definitions(pc_aubio PRIVATE HAVE_CONFIG_H)
target_compile_options(pc_aubio PRIVATE -O3)
set_target_properties(pc_aubio PROPERTIES POSITION_INDEPENDENT_CODE ON)
target_link_libraries(pc_aubio PUBLIC m)
