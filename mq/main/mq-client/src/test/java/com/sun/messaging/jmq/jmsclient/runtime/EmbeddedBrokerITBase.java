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

import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import com.sun.messaging.ConnectionConfiguration;
import com.sun.messaging.ConnectionFactory;

import jakarta.jms.Connection;
import jakarta.jms.JMSException;
import jakarta.jms.Session;

class EmbeddedBrokerITBase {

    private BrokerInstance brokerInstance;

    private Connection connection;

    protected Session session;

    static final String libHomePropertyName() {
        return "EmbeddedBrokerIT.libhome";
    }

    final String varHomePropertyName() {
        return "%s.%s".formatted(getPropertyPrefix(), "varhome");
    }

    final String portPropertyName() {
        return "%s.%s".formatted(getPropertyPrefix(), "port");
    }

    final String getPropertyPrefix() {
        return getClass().getSimpleName();
    }

    @BeforeEach
    final void setUpTest() throws ClassNotFoundException, IllegalAccessException, InstantiationException, JMSException {
        var libHome = getSystemPropertyOrThrow(libHomePropertyName());
        var varHome = getSystemPropertyOrThrow(varHomePropertyName());
        var port = getSystemPropertyOrThrow(portPropertyName());
        var args = new String[] {
                "-libhome", libHome,
                "-varhome", varHome,
                "-port", port,
                "-silent",
        };

        var clientRuntime = ClientRuntime.getRuntime();
        brokerInstance = clientRuntime.createBrokerInstance();
        var props = brokerInstance.parseArgs(args);

        brokerInstance.init(props, null);
        brokerInstance.start();

        var connectionFactory = new ConnectionFactory();
        connectionFactory.setProperty(ConnectionConfiguration.imqAddressList, "mq://localhost/direct");

        connection = connectionFactory.createConnection();
        connection.start();
        session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
    }

    static String getSystemPropertyOrThrow(String propertyName) {
        var propertyValue = Optional.ofNullable(System.getProperty(propertyName))
                .orElseThrow(() -> new NullPointerException("Set %s system property.".formatted(propertyName)));
        return propertyValue;
    }

    @AfterEach
    final void tearDownTest() throws JMSException {
        session.close();
        connection.close();
        brokerInstance.stop();
        brokerInstance.shutdown();
    }
}
