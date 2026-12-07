package com.example.jobTracker.integrationTest;

import com.example.jobTracker.email.Email;
import com.example.jobTracker.email.EmailException;
import com.example.jobTracker.email.EmailSender;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The website's contact form: messages go to the support inbox, with the sender as reply-to. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "email.support=support@trackr.test")
class ContactTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private EmailSender emailSender;

    private ResultActions contact(String topic, String email, String message) throws Exception {
        return mockMvc.perform(post("/api/contact").contentType(MediaType.APPLICATION_JSON)
                .content("{\"topic\":\"" + topic + "\",\"email\":\"" + email + "\",\"message\":\"" + message + "\"}"));
    }

    @Test
    void sendsTheMessage_toSupport_withTheSenderAsReplyTo() throws Exception {
        contact("BUG", "alex@student.se", "The board <b>won't</b> load\\nafter login").andExpect(status().isNoContent());

        ArgumentCaptor<Email> sent = ArgumentCaptor.forClass(Email.class);
        verify(emailSender).send(sent.capture());
        Email email = sent.getValue();
        assertThat(email.to()).isEqualTo("support@trackr.test");
        assertThat(email.replyTo()).isEqualTo("alex@student.se");
        assertThat(email.subject()).isEqualTo("[Trackr] Bug report from alex@student.se");
        assertThat(email.text()).contains("Topic: Bug report", "The board <b>won't</b> load\nafter login");
        // The message is shown as text, never as HTML.
        assertThat(email.html()).contains("&lt;b&gt;won't&lt;/b&gt;").doesNotContain("<b>won't</b>");
    }

    @Test
    void needsATopic_anEmail_andAMessage() throws Exception {
        contact("SPAM", "alex@student.se", "Hi").andExpect(status().isBadRequest()).andExpect(jsonPath("$.topic").exists());
        contact("FEEDBACK", "not-an-email", "Hi").andExpect(status().isBadRequest()).andExpect(jsonPath("$.email").exists());
        contact("FEEDBACK", "alex@student.se", " ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").exists());
        contact("FEEDBACK", "alex@student.se", "x".repeat(5001)).andExpect(status().isBadRequest());
        verify(emailSender, never()).send(any());
    }

    @Test
    void saysSo_whenTheMessageCantBeSent() throws Exception {
        doThrow(new EmailException("Resend is down")).when(emailSender).send(any());
        contact("REFUND", "alex@student.se", "Please refund me").andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.contact").value(org.hamcrest.Matchers.containsString("support@trackr.test")));
    }
}
