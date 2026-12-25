#pragma once

#include <cstdint>
#include <string>
#include <vector>

/**
 * SuchMusic 本地小模型推理引擎（llama.cpp 封装）。
 *
 * - 线程安全：同一 engine 的 generate / classify 串行执行
 * - 取消：llm_cancel 会把当前生成/计算中途中止（取消标记在下一次调用开始时复位）
 * - 文本：UTF-8
 */
struct LlmEngine;

LlmEngine * llm_create(const char * model_path, int n_ctx, int n_threads);

void llm_destroy(LlmEngine * engine);

void llm_cancel(LlmEngine * engine);

/** 生成文本（max_tokens 上限，temperature / top_p 采样，seed 固定可复现）。 */
std::string llm_generate(
        LlmEngine * engine,
        const char * prompt,
        int max_tokens,
        float temperature,
        float top_p,
        int seed);

/**
 * 候选文本的序列对数似然（用于零样本分类，不做采样生成）。
 * 每个候选得分 = log P(candidate_tokens | prompt) + log P(eos | prompt + candidate)。
 * 分数越高越匹配；若失败返回空数组。
 */
std::vector<float> llm_classify(
        LlmEngine * engine,
        const char * prompt,
        const std::vector<std::string> & candidates);

/** 统计文本 token 数（调试 / 预算控制用）。 */
int32_t llm_token_count(LlmEngine * engine, const char * text);
