/*
 * Copyright (c) 2026 Contributors to the Eclipse Foundation
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v. 2.0, which is available at
 * http://www.eclipse.org/legal/epl-2.0.
 *
 * This Source Code may also be made available under the following Secondary
 * Licenses when the conditions for such availability set forth in the
 * Eclipse Public License v. 2.0 are satisfied: GNU General Public License,
 * version 2 with the GNU Classpath Exception, which is available at
 * https://www.gnu.org/software/classpath/license.html.
 *
 * SPDX-License-Identifier: EPL-2.0 OR GPL-2.0 WITH Classpath-exception-2.0
 */

package com.sun.messaging.jmq.jmsclient.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;

import jakarta.jms.TextMessage;

class EmbeddedBroker_PublishToTopic_IT extends EmbeddedBrokerITBase {
    @Test
    void publishToTopic() throws Exception {
        var topic = session.createTopic("exampleTopic");
        try (var consumer1 = session.createConsumer(topic);
             var consumer2 = session.createConsumer(topic);
             var producer = session.createProducer(topic)) {
            var message = session.createTextMessage("This is a message published to topic.");
            producer.send(message);

            var receivedMessage1 = consumer1.receive(1_000);
            var receivedMessage2 = consumer2.receive(1_000);

            var text1 = assertThat(receivedMessage1)
                    .asInstanceOf(InstanceOfAssertFactories.type(TextMessage.class))
                    .actual()
                    .getText();
            var text2 = assertThat(receivedMessage2)
                    .asInstanceOf(InstanceOfAssertFactories.type(TextMessage.class))
                    .actual()
                    .getText();
            assertThat(text1).isEqualTo("This is a message published to topic.");
            assertThat(text2).isEqualTo("This is a message published to topic.");
        }
    }
}
