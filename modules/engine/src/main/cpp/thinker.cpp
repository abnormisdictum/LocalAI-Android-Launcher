#include "thinker.h"

#include <algorithm>
#include <stdexcept>

namespace {
constexpr int CONTEXT_TOKENS = 4096;
constexpr int BATCH_TOKENS = 256;
constexpr int MOST_ANSWER_TOKENS = 512;
constexpr int THREADS = 4; // the fast cores of a phone: the slow ones only hold them up
constexpr float TEMPERATURE = 0.2f; // small models choose tools best when they don't wander

common_chat_templates_inputs inputs_of(const std::string & messages, const std::string & tools) {
    common_chat_templates_inputs inputs;
    inputs.messages = common_chat_msgs_parse_oaicompat(common_json::parse(messages));
    inputs.tools = common_chat_tools_parse_oaicompat(common_json::parse(tools));
    inputs.enable_thinking = false;
    inputs.reasoning_format = COMMON_REASONING_FORMAT_AUTO; // thoughts, if any, are kept out of the answer
    return inputs;
}
}

std::atomic<int> Thinker::stopped{0};

llama_model * Thinker::load(FILE * file, int request) {
    llama_backend_init();
    auto params = llama_model_default_params();
    params.progress_callback = [](float, void * request) { return wanted(*static_cast<int *>(request)); };
    params.progress_callback_user_data = &request;
    return llama_model_load_from_file_ptr(file, params);
}

Thinker::Thinker(FILE * file, int request) : model(load(file, request)), current(request) {
    check_wanted(request);
    if (!model) throw std::runtime_error("This file isn't an AI model the launcher can use.");
    auto params = llama_context_default_params();
    params.n_ctx = CONTEXT_TOKENS;
    params.n_batch = BATCH_TOKENS;
    params.n_threads = THREADS;
    params.n_threads_batch = THREADS;
    params.abort_callback = [](void * self) { return !wanted(static_cast<Thinker *>(self)->current); };
    params.abort_callback_data = this;
    context.reset(llama_init_from_model(model.get(), params));
    if (!context) throw std::runtime_error("The phone has too little free memory for this AI model.");
    batch.reset(llama_batch_ext_init(context.get()));
    templates = common_chat_templates_init(model.get(), "");
}

std::string Thinker::answer(int request, const std::string & messages, const std::string & tools, const std::function<void(const std::string &)> & on_words) {
    current = request;
    check_wanted(request);
    common_chat_session chat(templates.get(), llama_model_get_vocab(model.get()), inputs_of(messages, tools));
    read(tokens_of(chat.prompt().str()));
    return write(chat, on_words).to_json_oaicompat().dump();
}

std::vector<llama_token> Thinker::tokens_of(const std::string & prompt) const {
    auto tokens = common_tokenize(context.get(), prompt, true, true);
    if (tokens.size() > CONTEXT_TOKENS - MOST_ANSWER_TOKENS) throw std::runtime_error("That is too long for the AI on this phone.");
    return tokens;
}

// Reads the prompt, except for the start that is still held from the last time: the rules and tools stay the same.
void Thinker::read(const std::vector<llama_token> & prompt) {
    for (size_t at = keep_same_start(prompt); at < prompt.size(); at += BATCH_TOKENS) {
        take_in(prompt.data() + at, std::min<size_t>(BATCH_TOKENS, prompt.size() - at));
    }
}

// Forgets everything after the start that the prompt shares with what is held, and gives that start's length.
size_t Thinker::keep_same_start(const std::vector<llama_token> & prompt) {
    size_t same = 0;
    while (same < held.size() && same + 1 < prompt.size() && held[same] == prompt[same]) same++;
    auto * memory = llama_get_memory(context.get());
    if (!llama_memory_seq_rm(memory, 0, same, -1)) { // some kinds of model can only forget everything
        llama_memory_clear(memory, true);
        same = 0;
    }
    held.resize(same);
    return same;
}

void Thinker::take_in(const llama_token * tokens, int count) {
    fill_batch(tokens, count);
    if (llama_process(context.get(), LLAMA_PROCESS_TYPE_DECODE, batch.get()) != 0) {
        llama_memory_clear(llama_get_memory(context.get()), true);
        held.clear();
        check_wanted(current);
        throw std::runtime_error("The AI on this phone couldn't go on.");
    }
    held.insert(held.end(), tokens, tokens + count);
}

// Puts the tokens in the batch, right after what is held. Only the last one is asked what comes next.
void Thinker::fill_batch(const llama_token * tokens, int count) {
    llama_batch_ext_clear(batch.get());
    for (int i = 0; i < count; i++) {
        const llama_pos place = held.size() + i;
        const int at = llama_batch_ext_add_token(batch.get(), 0, tokens[i]);
        if (at < 0) throw std::runtime_error("The AI on this phone couldn't go on.");
        llama_batch_ext_set_pos(batch.get(), at, &place);
    }
    llama_batch_ext_set_output_logits(batch.get(), count - 1, true);
}

common_chat_msg Thinker::write(common_chat_session & chat, const std::function<void(const std::string &)> & on_words) {
    const auto * vocab = llama_model_get_vocab(model.get());
    common_params_sampling sampling;
    sampling.temp = TEMPERATURE;
    chat.apply_sampling(sampling);
    common_sampler_ptr sampler(common_sampler_init(model.get(), sampling));
    for (int written = 0; written < MOST_ANSWER_TOKENS; written++) {
        check_wanted(current);
        llama_token token = common_sampler_sample(sampler.get(), context.get(), -1);
        common_sampler_accept(sampler.get(), token, true);
        if (llama_vocab_is_eog(vocab, token)) break;
        on_words(chat.feed(common_chat_input(common_token_to_piece(context.get(), token))).content);
        take_in(&token, 1);
    }
    return chat.finish();
}

void Thinker::check_wanted(int request) {
    if (!wanted(request)) throw std::runtime_error("Stopped.");
}
