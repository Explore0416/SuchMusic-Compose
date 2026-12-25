#include "llm_engine.h"

#include "llama.h"

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <mutex>
#include <random>
#include <vector>

struct LlmEngine {
    llama_model * model = nullptr;
    llama_context * ctx = nullptr;
    const llama_vocab * vocab = nullptr;
    std::mutex mutex;
    std::atomic<bool> cancel{false};
    int n_ctx = 2048;
    int n_threads = 4;
};

namespace {

std::once_flag g_backend_once;

bool abort_callback(void * data) {
    auto * engine = static_cast<LlmEngine *>(data);
    return engine->cancel.load(std::memory_order_relaxed);
}

int32_t tokenize(const llama_vocab * vocab, const std::string & text, std::vector<llama_token> & out, bool parse_special) {
    const int32_t needed = -llama_tokenize(
            vocab, text.c_str(), static_cast<int32_t>(text.size()), nullptr, 0, false, parse_special);
    if (needed <= 0) {
        out.clear();
        return 0;
    }
    out.resize(static_cast<size_t>(needed));
    const int32_t n = llama_tokenize(
            vocab, text.c_str(), static_cast<int32_t>(text.size()), out.data(), needed, false, parse_special);
    if (n < 0) {
        out.clear();
        return 0;
    }
    out.resize(static_cast<size_t>(n));
    return n;
}

bool decode_prompt(LlmEngine * e, const std::vector<llama_token> & tokens, bool keep_last_logits) {
    if (tokens.empty()) return false;
    const int32_t n_prompt = static_cast<int32_t>(tokens.size());
    if (n_prompt >= e->n_ctx) return false;

    llama_batch_ext * batch = llama_batch_ext_init(e->ctx);
    if (!batch) return false;

    bool ok = true;
    int32_t pos = 0;
    while (pos < n_prompt) {
        const int32_t chunk = std::min<int32_t>(n_prompt - pos, 512);
        llama_batch_ext_clear(batch);
        for (int32_t i = 0; i < chunk; ++i) {
            const int32_t idx = llama_batch_ext_add_token(batch, 0, tokens[static_cast<size_t>(pos + i)]);
            if (idx < 0) { ok = false; break; }
            const llama_pos p = pos + i;
            llama_batch_ext_set_pos(batch, idx, &p);
            if (keep_last_logits && pos + i == n_prompt - 1) {
                llama_batch_ext_set_output_logits(batch, idx, true);
            }
        }
        if (!ok) break;
        if (llama_process(e->ctx, LLAMA_PROCESS_TYPE_DECODE, batch) != 0) {
            ok = false;
            break;
        }
        pos += chunk;
    }

    llama_batch_ext_free(batch);
    return ok;
}

float log_softmax_at(const float * logits, int32_t n_vocab, llama_token token) {
    float max_v = logits[0];
    for (int32_t i = 1; i < n_vocab; ++i) {
        if (logits[i] > max_v) max_v = logits[i];
    }
    double sum = 0.0;
    for (int32_t i = 0; i < n_vocab; ++i) {
        sum += std::exp(static_cast<double>(logits[i] - max_v));
    }
    const double log_z = static_cast<double>(max_v) + std::log(sum);
    return static_cast<float>(static_cast<double>(logits[token]) - log_z);
}

llama_token im_end_token(const llama_vocab * vocab) {
    std::vector<llama_token> toks;
    if (tokenize(vocab, "<|im_end|>", toks, true) == 1) return toks[0];
    const llama_token eot = llama_vocab_eot(vocab);
    if (eot >= 0) return eot;
    return llama_vocab_eos(vocab);
}

} // namespace

LlmEngine * llm_create(const char * model_path, int n_ctx, int n_threads) {
    if (!model_path || !*model_path) return nullptr;
    std::call_once(g_backend_once, []() { llama_backend_init(); });

    llama_model_params mparams = llama_model_default_params();
    mparams.n_gpu_layers = 0;
    llama_model * model = llama_model_load_from_file(model_path, mparams);
    if (!model) return nullptr;

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = static_cast<uint32_t>(std::max(512, n_ctx));
    cparams.n_batch = 512;
    cparams.n_ubatch = 512;
    cparams.n_threads = n_threads;
    cparams.n_threads_batch = n_threads;
    cparams.no_perf = true;

    llama_context * ctx = llama_init_from_model(model, cparams);
    if (!ctx) {
        llama_model_free(model);
        return nullptr;
    }

    auto * engine = new LlmEngine();
    engine->model = model;
    engine->ctx = ctx;
    engine->vocab = llama_model_get_vocab(model);
    engine->n_ctx = static_cast<int>(cparams.n_ctx);
    engine->n_threads = n_threads;
    llama_set_abort_callback(ctx, abort_callback, engine);
    return engine;
}

void llm_destroy(LlmEngine * engine) {
    if (!engine) return;
    {
        std::lock_guard<std::mutex> lock(engine->mutex);
        if (engine->ctx) llama_free(engine->ctx);
        if (engine->model) llama_model_free(engine->model);
        engine->ctx = nullptr;
        engine->model = nullptr;
    }
    delete engine;
}

void llm_cancel(LlmEngine * engine) {
    if (!engine) return;
    engine->cancel.store(true, std::memory_order_relaxed);
}

int32_t llm_token_count(LlmEngine * engine, const char * text) {
    if (!engine || !text) return 0;
    std::lock_guard<std::mutex> lock(engine->mutex);
    std::vector<llama_token> toks;
    return tokenize(engine->vocab, text, toks, true);
}

std::string llm_generate(
        LlmEngine * engine,
        const char * prompt,
        int max_tokens,
        float temperature,
        float top_p,
        int seed) {
    if (!engine || !prompt) return {};
    std::lock_guard<std::mutex> lock(engine->mutex);
    engine->cancel.store(false, std::memory_order_relaxed);

    std::vector<llama_token> prompt_tokens;
    tokenize(engine->vocab, prompt, prompt_tokens, true);
    if (prompt_tokens.empty() || static_cast<int>(prompt_tokens.size()) >= engine->n_ctx) return {};

    max_tokens = std::min(max_tokens, engine->n_ctx - static_cast<int>(prompt_tokens.size()) - 4);
    if (max_tokens <= 0) return {};

    llama_memory_clear(llama_get_memory(engine->ctx), true);
    if (!decode_prompt(engine, prompt_tokens, true)) return {};

    auto sparams = llama_sampler_chain_default_params();
    sparams.no_perf = true;
    llama_sampler * chain = llama_sampler_chain_init(sparams);
    llama_sampler_chain_add(chain, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(chain, llama_sampler_init_top_p(std::max(0.0f, std::min(1.0f, top_p)), 1));
    llama_sampler_chain_add(chain, llama_sampler_init_temp(std::max(0.01f, temperature)));
    llama_sampler_chain_add(chain, llama_sampler_init_dist(static_cast<uint32_t>(seed)));

    std::string output;
    int32_t pos = static_cast<int32_t>(prompt_tokens.size());
    llama_batch_ext * batch = llama_batch_ext_init(engine->ctx);

    for (int i = 0; i < max_tokens; ++i) {
        if (engine->cancel.load(std::memory_order_relaxed)) break;

        const llama_token token = llama_sampler_sample(chain, engine->ctx, -1);
        if (llama_vocab_is_eog(engine->vocab, token)) break;
        llama_sampler_accept(chain, token);

        char buf[256];
        const int32_t n = llama_token_to_piece(engine->vocab, token, buf, sizeof(buf), 0, true);
        if (n > 0) output.append(buf, static_cast<size_t>(n));

        llama_batch_ext_clear(batch);
        const int32_t idx = llama_batch_ext_add_token(batch, 0, token);
        if (idx < 0) break;
        const llama_pos p = pos++;
        llama_batch_ext_set_pos(batch, idx, &p);
        llama_batch_ext_set_output_logits(batch, idx, true);
        if (llama_process(engine->ctx, LLAMA_PROCESS_TYPE_DECODE, batch) != 0) break;
    }

    llama_batch_ext_free(batch);
    llama_sampler_free(chain);
    llama_memory_clear(llama_get_memory(engine->ctx), true);
    return output;
}

std::vector<float> llm_classify(
        LlmEngine * engine,
        const char * prompt,
        const std::vector<std::string> & candidates) {
    if (!engine || !prompt || candidates.empty()) return {};
    std::lock_guard<std::mutex> lock(engine->mutex);
    engine->cancel.store(false, std::memory_order_relaxed);

    std::vector<llama_token> prompt_tokens;
    tokenize(engine->vocab, prompt, prompt_tokens, true);
    if (prompt_tokens.empty() || static_cast<int>(prompt_tokens.size()) >= engine->n_ctx - 32) return {};

    llama_memory_clear(llama_get_memory(engine->ctx), true);
    if (!decode_prompt(engine, prompt_tokens, true)) return {};

    const int32_t n_vocab = llama_vocab_n_tokens(engine->vocab);
    const float * first_logits = llama_get_logits_ith(engine->ctx, -1);
    if (!first_logits) return {};
    // 保存 prompt 末位 logits（后续解码会覆盖输出缓冲）
    std::vector<float> prompt_logits(first_logits, first_logits + n_vocab);

    const int32_t prompt_len = static_cast<int32_t>(prompt_tokens.size());
    const llama_token eos = im_end_token(engine->vocab);
    const llama_memory_t mem = llama_get_memory(engine->ctx);

    std::vector<float> scores;
    scores.reserve(candidates.size());

    llama_batch_ext * batch = llama_batch_ext_init(engine->ctx);
    if (!batch) return {};

    for (const std::string & candidate : candidates) {
        std::vector<llama_token> toks;
        tokenize(engine->vocab, candidate, toks, false);
        if (toks.empty()) {
            scores.push_back(-1e9f);
            continue;
        }

        float score = log_softmax_at(prompt_logits.data(), n_vocab, toks[0]);

        // 清除上一个候选的 KV，只保留 prompt 段
        llama_memory_seq_rm(mem, 0, prompt_len, -1);

        llama_batch_ext_clear(batch);
        bool ok = true;
        for (size_t i = 0; i < toks.size(); ++i) {
            const int32_t idx = llama_batch_ext_add_token(batch, 0, toks[i]);
            if (idx < 0) { ok = false; break; }
            const llama_pos p = prompt_len + static_cast<int32_t>(i);
            llama_batch_ext_set_pos(batch, idx, &p);
            llama_batch_ext_set_output_logits(batch, idx, true);
        }
        if (!ok || llama_process(engine->ctx, LLAMA_PROCESS_TYPE_DECODE, batch) != 0) {
            scores.push_back(-1e9f);
            continue;
        }

        // 每个候选 token 位置的输出了下一 token 的 logits
        for (size_t i = 1; i < toks.size(); ++i) {
            const float * logits = llama_get_logits_ith(engine->ctx, static_cast<int32_t>(i - 1));
            if (!logits) { ok = false; break; }
            score += log_softmax_at(logits, n_vocab, toks[i]);
        }
        if (ok && eos >= 0) {
            const float * last_logits = llama_get_logits_ith(engine->ctx, static_cast<int32_t>(toks.size()) - 1);
            if (last_logits) score += log_softmax_at(last_logits, n_vocab, eos);
        }
        scores.push_back(score);
    }

    llama_batch_ext_free(batch);
    llama_memory_clear(llama_get_memory(engine->ctx), true);
    return scores;
}
