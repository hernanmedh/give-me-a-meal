package com.givemeameal.interpretation.adapter;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.*;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class OpenAiInterpretationAdapterTest {
    final ChatModel model=mock(ChatModel.class, withSettings().mockMaker(org.mockito.MockMakers.SUBCLASS));
    final OpenAiInterpretationAdapter adapter=new OpenAiInterpretationAdapter(ChatClient.builder(model));
    OpenAiInterpretationAdapterTest() { when(model.getOptions()).thenReturn(OpenAiChatOptions.builder().build()); }
    void response(String json) { when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(json))))); }
    @Test void sendsOnlyInstructionAndGenericSchemaWithStorageDisabled() {
        response("""
                {"items":[{"operation":"ADD","ingredientName":"avocados","quantity":"2","unit":"count","location":null,"expiryDate":null}]}
                """);
        var items=adapter.interpret("I bought 2 avocados");
        assertThat(items).hasSize(1);assertThat(items.getFirst().quantity()).isEqualTo("2");
        var prompt=ArgumentCaptor.forClass(Prompt.class);verify(model).call(prompt.capture());
        var options=(OpenAiChatOptions)prompt.getValue().getOptions();
        assertThat(options.getStore()).isFalse();assertThat(options.getOutputSchema()).contains("ingredientName","items");
        assertThat(prompt.getValue().getUserMessage().getText()).contains("I bought 2 avocados");
        assertThat(prompt.getValue().getSystemMessage().getText()).doesNotContain("pantry_id","owner_id","actor_id");
    }
    @Test void malformedOutputAndProviderDiagnosticsNeverEscapeAdapter() {
        when(model.call(any(Prompt.class))).thenThrow(new IllegalStateException("provider secret diagnostic"));
        assertThatThrownBy(()->adapter.interpret("synthetic prompt")).hasMessage("INTERPRETATION_UNAVAILABLE").hasNoCause();
        response("{\"items\":[null]}");
        assertThatThrownBy(()->adapter.interpret("synthetic prompt")).hasMessage("INTERPRETATION_UNAVAILABLE");
        response("{\"items\":[{\"ingredientName\":\""+"x".repeat(121)+"\"}]}");
        assertThatThrownBy(()->adapter.interpret("synthetic prompt")).hasMessage("INTERPRETATION_UNAVAILABLE");
    }
    @Test void boundedInputNeverCallsProviderAndUnrelatedInputCanReturnNoCandidates() {
        assertThatThrownBy(()->adapter.interpret(" ")).hasMessage("UNSUPPORTED_INSTRUCTION");
        assertThatThrownBy(()->adapter.interpret("x".repeat(4001))).hasMessage("UNSUPPORTED_INSTRUCTION");
        verifyNoInteractions(model);
        response("{\"items\":[]}");assertThat(adapter.interpret("unrelated")).isEmpty();
    }
}
