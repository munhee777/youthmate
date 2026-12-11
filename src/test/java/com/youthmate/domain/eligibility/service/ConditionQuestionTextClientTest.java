package com.youthmate.domain.eligibility.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;

// 유료 호출 없이 가짜 ChatModel로 실제로 보내는 메시지만 확인한다
class ConditionQuestionTextClientTest {

    @Test
    void 시스템_프롬프트와_원문의_중괄호가_템플릿으로_처리되지_않고_그대로_간다() {
        ChatModel model = mock(ChatModel.class);
        given(model.getOptions()).willReturn(OpenAiChatOptions.builder().build());
        given(model.call(any(Prompt.class))).willReturn(new ChatResponse(
                List.of(new Generation(new AssistantMessage("{\"displayText\":\"쉬운 말\"}")))));
        var client = new ConditionQuestionTextClient(ChatClient.builder(model),
                new ConditionQuestionTextProperties(true, 1, "test-model"));
        String source = "추가 자격: {지역} 거주자 {\"a\": 1} {{중괄호}}";

        assertThat(client.rewrite(source)).isEqualTo("쉬운 말");

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(model).call(captor.capture());
        var messages = captor.getValue().getInstructions();
        assertThat(messages).filteredOn(m -> m.getMessageType() == MessageType.SYSTEM)
                .singleElement().extracting(m -> m.getText()).asString()
                .isEqualTo(ConditionQuestionTextClient.SYSTEM_PROMPT);
        assertThat(messages).filteredOn(m -> m.getMessageType() == MessageType.USER)
                .singleElement().extracting(m -> m.getText()).isEqualTo(source);
    }
}
