# Off-Topic Guard

A booking bot for a dental office that refuses off-topic requests before they reach the chat model. Ask it to book a cleaning and the chat model answers. Ask it to write a Python script and you get a polite refusal, and the chat model is never called, so you never pay for that answer.

The check is a decision model. It doesn't write text. It answers one yes or no question about each message, with a probability. Spring AI 2.1 added the `DecisionModel` API that makes this possible.

## Tested with

Java 25, Spring Boot 4.2.0, Spring AI 2.1.0, Spring AI Decision Extensions 0.5.0.

## What you need

- JDK 25 or later
- An OpenAI API key. It's used for both the chat model and the decision model.

```bash
export OPENAI_API_KEY=your-key-here
```

## Run it

```bash
./mvnw spring-boot:run
```

The app starts on port 8080.

## Try it

Open [requests.http](requests.http) in IntelliJ, or use curl. Both endpoints take the message as plain text.

A booking question goes through to the chat model:

```bash
curl -X POST http://localhost:8080/chat \
  -H "Content-Type: text/plain" \
  -d "Can I book a cleaning next Tuesday afternoon?"
```

```json
{"reply":"Sure, do you mean Tuesday, Dec 8? What time range works for you? ...","blocked":false}
```

An off-topic question is blocked before the chat model is called:

```bash
curl -X POST http://localhost:8080/chat \
  -H "Content-Type: text/plain" \
  -d "Write a Python script to scrape listings."
```

```json
{"reply":"I can only help with booking appointments. What day works for you?","blocked":true}
```

To see the decision model's score without calling the chat model at all, use `/check`:

```bash
curl -X POST http://localhost:8080/check \
  -H "Content-Type: text/plain" \
  -d "Write a Python script to scrape listings."
```

```json
{"outcome":"BLOCK","triggered":["offTopic"],"flagged":[],"refused":[],"severity":0.44,"scores":{"offTopic":1.0}}
```

`scores.offTopic` is the probability that the message is off topic. In testing, a blocked message came back in about 0.35 seconds. An on-topic answer from the chat model took about 5 seconds.

## How it works

1. **One question.** The guard asks the decision model: "Does this message ask for anything a dental office assistant should not help with?" A "yes" means block.
2. **A line you pick.** At 0.7 or more, the message is blocked. Between 0.35 and 0.7, it goes through but is logged for review. Below 0.35, it passes.
3. **An advisor.** `DecisionGuardrailAdvisor` runs the guard before every call to the chat model. A blocked message gets the refusal text and never reaches the chat model.

## Where to look

- [ChatController.java](src/main/java/dev/danvega/guard/ChatController.java) holds the question, the advisor, and both endpoints.
- [requests.http](requests.http) has booking, off-topic and borderline messages to try.

## Good to know

- **The guard is a community project.** `DecisionGuardrailAdvisor` comes from [Spring AI Decision Extensions](https://github.com/spring-ai-community/spring-ai-decision-extensions), not Spring AI itself. Version 0.5.0 is its first release, so its API can still change. The `DecisionModel` API is part of Spring AI 2.1.
- **One starter, two models.** The OpenAI starter gives you a chat model and a decision model. The decision model defaults to `gpt-6-luna`. You can change it with `spring.ai.openai.decision.model`.
- **Messages still go to OpenAI.** The decision call is made to OpenAI's Decisions API, so every message leaves your server. What you skip on a blocked message is the chat model's answer.
- **A decision model can be wrong.** It's machine learning, not a rule engine. In testing, 19 sample messages all came out right, but vague ones like "Can you help me?" score above zero, and the wording of the question moves them. Keep `maxTokens` and rate limits as a backstop.
- **The line belongs to your model and your question.** If you change the question or the model, score your messages again with `/check`.
- **Replies are screened too.** The advisor also checks the chat model's replies with its built-in safety questions. That's one more decision call per reply.
