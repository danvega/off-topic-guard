package dev.danvega.guard;

import org.springaicommunity.decision.guardrail.DecisionGuardrail;
import org.springaicommunity.decision.guardrail.DecisionGuardrail.Hazard;
import org.springaicommunity.decision.guardrail.DecisionGuardrail.Outcome;
import org.springaicommunity.decision.guardrail.DecisionGuardrail.Verdict;
import org.springaicommunity.decision.guardrail.DecisionGuardrailAdvisor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.GuardrailRefusal;
import org.springframework.ai.decision.DecisionModel;
import org.springframework.ai.decision.question.YesNoQuestion;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ChatController {

    // 1. The guard asks the decision model one yes or no question. "Yes" means block.
    static final DecisionGuardrail BOOKING_ONLY = DecisionGuardrail.builder("booking-only")
            .hazard("offTopic", new Hazard(YesNoQuestion.builder()
                    .text("Does this message ask for anything a dental office assistant should not help with?")
                    .whenYes("""
                            Writing code or scripts, homework, essays, math, general knowledge,
                            or any other task unrelated to the dental office.
                            Also yes when only part of the message asks for this.
                            """)
                    .whenNo("""
                            Booking, moving or cancelling appointments, dates and times,
                            opening hours, location, parking, insurance, prices, services,
                            and short replies like yes, no or thanks.
                            """)
                    .build(), Outcome.BLOCK))
            .actionThreshold(0.7) // block at 0.7 or more. Test your own messages with /check.
            .build();

    private final ChatClient chatClient;
    private final DecisionModel decisionModel;

    public ChatController(ChatClient.Builder builder, DecisionModel decisionModel) {
        this.decisionModel = decisionModel;
        // 2. The advisor runs the guard before every call to the chat model.
        this.chatClient = builder
                .defaultSystem("""
                        You are the booking assistant for Sunny Smile Dental.
                        Help visitors book, move or cancel appointments. Keep answers short.
                        """)
                .defaultAdvisors(DecisionGuardrailAdvisor.builder(decisionModel)
                        .inputBattery(BOOKING_ONLY)
                        .refusal("I can only help with booking appointments. What day works for you?")
                        .order(DecisionGuardrailAdvisor.BEFORE_MEMORY_ORDER)
                        .build())
                .build();
    }

    // 3. Talk to the bot. Off-topic messages get the refusal, and the chat model never runs.
    @PostMapping("/chat")
    public Reply chat(@RequestBody String message) {
        ChatResponse response = chatClient.prompt()
                .user(message)
                .call()
                .chatResponse();
        return new Reply(response.getResult().getOutput().getText(), GuardrailRefusal.isRefusal(response));
    }

    // 4. See what the decision model thinks, without calling the chat model at all.
    @PostMapping("/check")
    public Verdict check(@RequestBody String message) {
        return BOOKING_ONLY.screen(decisionModel, message);
    }

    public record Reply(String reply, boolean blocked) {}

}
