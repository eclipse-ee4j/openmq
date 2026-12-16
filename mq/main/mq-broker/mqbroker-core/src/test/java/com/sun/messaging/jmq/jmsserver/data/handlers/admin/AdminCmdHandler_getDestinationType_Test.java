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

package com.sun.messaging.jmq.jmsserver.data.handlers.admin;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AdminCmdHandler_getDestinationType_Test {
    private AdminCmdHandler adminCmdHandler = new AdminCmdHandler();

    @ParameterizedTest
    @CsvSource(value = {
        "1|Queue",
        "2|Topic",
        "4|Destination type unknown (mask: 0x00000004, not a Queue, not a Topic)",
        "8|Destination type unknown (mask: 0x00000008, not a Queue, not a Topic)",
    }, delimiter = '|')
    void test(int mask, String expectedType) {
        assertThat(adminCmdHandler.getDestinationType(mask)).isEqualTo(expectedType);
    }
}
