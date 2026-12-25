#include "llm_engine.h"

#include <algorithm>
#include <cstdio>
#include <cstdlib>
#include <fstream>
#include <iostream>
#include <sstream>
#include <string>
#include <vector>

static std::string read_file(const char * path) {
    std::ifstream in(path, std::ios::binary);
    if (!in) return {};
    std::ostringstream ss;
    ss << in.rdbuf();
    return ss.str();
}

int main(int argc, char ** argv) {
    if (argc < 3) {
        fprintf(stderr, "usage: llm_test <model> classify <prompt.txt> <candidates.txt>\n");
        fprintf(stderr, "       llm_test <model> generate <prompt.txt> [max_tokens temp top_p seed]\n");
        return 1;
    }
    const std::string mode = argv[2];
    LlmEngine * engine = llm_create(argv[1], 2048, 5);
    if (!engine) {
        fprintf(stderr, "failed to load model\n");
        return 2;
    }

    if (mode == "classify") {
        if (argc < 5) return 1;
        std::string prompt = read_file(argv[3]);
        std::vector<std::string> candidates;
        std::ifstream in(argv[4]);
        std::string line;
        while (std::getline(in, line)) {
            if (!line.empty() && line.back() == '\r') line.pop_back();
            if (!line.empty()) candidates.push_back(line);
        }
        // warmup / prompt once to measure
        auto scores = llm_classify(engine, prompt.c_str(), candidates);
        if (scores.size() != candidates.size()) {
            fprintf(stderr, "classify failed (scores=%zu candidates=%zu)\n", scores.size(), candidates.size());
            llm_destroy(engine);
            return 3;
        }
        std::vector<size_t> order(candidates.size());
        for (size_t i = 0; i < order.size(); ++i) order[i] = i;
        std::sort(order.begin(), order.end(), [&](size_t a, size_t b) { return scores[a] > scores[b]; });
        for (size_t idx : order) {
            printf("%.3f\t%s\n", scores[idx], candidates[idx].c_str());
        }
    } else if (mode == "generate") {
        if (argc < 4) return 1;
        std::string prompt = read_file(argv[3]);
        int max_tokens = argc > 4 ? atoi(argv[4]) : 120;
        float temp = argc > 5 ? static_cast<float>(atof(argv[5])) : 0.3f;
        float top_p = argc > 6 ? static_cast<float>(atof(argv[6])) : 0.9f;
        int seed = argc > 7 ? atoi(argv[7]) : 42;
        std::string out = llm_generate(engine, prompt.c_str(), max_tokens, temp, top_p, seed);
        fputs(out.c_str(), stdout);
        fputs("\n", stdout);
    } else {
        fprintf(stderr, "unknown mode: %s\n", mode.c_str());
    }

    llm_destroy(engine);
    return 0;
}
