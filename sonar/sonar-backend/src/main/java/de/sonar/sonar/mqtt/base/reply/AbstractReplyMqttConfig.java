package de.sonar.sonar.mqtt.base.reply;

import de.sonar.sonar.mqtt.base.JsonPahoMessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.integration.channel.DirectChannel;
import org.springframework.integration.dsl.IntegrationFlow;
import org.springframework.integration.mqtt.core.MqttPahoClientFactory;
import org.springframework.integration.mqtt.inbound.MqttPahoMessageDrivenChannelAdapter;
import org.springframework.integration.mqtt.outbound.MqttPahoMessageHandler;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;

/**
 * Abstract configuration class for MQTT reply handling.
 */
public abstract class AbstractReplyMqttConfig {

    @Value("${spring.application.name}")
    private String applicationName;

    @Value("${mqtt.auto-startup:true}")
    private boolean autoStartup;

    protected abstract String getTopic();

    // 2. Inbound: Request

    public MessageChannel mqttRequestInboundChannel() {
        return new DirectChannel();
    }

    public IntegrationFlow mqttRequestInboundFlow(
            MqttPahoMessageDrivenChannelAdapter mqttRequestInbound) {
        return IntegrationFlow.from(mqttRequestInbound)
                .channel(mqttRequestInboundChannel())
                .get();
    }

    public MqttPahoMessageDrivenChannelAdapter mqttRequestInbound(
            MqttPahoClientFactory factory,
            JsonPahoMessageConverter converter) {
        MqttPahoMessageDrivenChannelAdapter adapter =
                new MqttPahoMessageDrivenChannelAdapter(
                        applicationName + "_requestReceiverClient_" + getTopic(), factory, "request/topic/" + getTopic());
        adapter.setConverter(converter);
        adapter.setAutoStartup(autoStartup);
        return adapter;
    }

    // 3. Outbound: Response

    public MessageChannel mqttReplyOutboundChannel() {
        return new DirectChannel();
    }

    public IntegrationFlow mqttReplyOutboundFlow(MessageHandler mqttReplyOutbound) {
        return IntegrationFlow.from(mqttReplyOutboundChannel())
                .handle(mqttReplyOutbound)
                .get();
    }

    public MessageHandler mqttReplyOutbound(
            MqttPahoClientFactory factory,
            JsonPahoMessageConverter converter) {
        MqttPahoMessageHandler handler = new MqttPahoMessageHandler(
                applicationName + "_responsePublisherClient_" + getTopic(), factory);
        handler.setAsync(true);
        handler.setDefaultTopic("reply/topic/" + getTopic());
        handler.setConverter(converter);
        return handler;
    }
}