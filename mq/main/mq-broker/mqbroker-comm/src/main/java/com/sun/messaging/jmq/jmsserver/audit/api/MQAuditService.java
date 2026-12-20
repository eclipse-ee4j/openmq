/*
 * Copyright (c) 2004, 2017 Oracle and/or its affiliates. All rights reserved.
 * Copyright (c) 2020 Contributors to the Eclipse Foundation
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

package com.sun.messaging.jmq.jmsserver.audit.api;

import com.sun.messaging.jmq.util.log.Logger;
import com.sun.messaging.jmq.jmsserver.comm.CommGlobals;
import com.sun.messaging.jmq.jmsserver.resources.BrokerResources;
import com.sun.messaging.jmq.jmsserver.util.BrokerException;

import java.lang.reflect.InvocationTargetException;

/**
 * This class contains a static method to obtain a singleton MQAuditSession instance which takes care of writing audit
 * logs for the rest of the broker. It is also a service factory for obtaining instances of a MQAuditSession for various
 * types of implementations.
 * <p>
 * Audit logging is an EE feature.
 *
 */
public class MQAuditService {
    private static final Object CLASS_LOCK = new Object();

    static Logger logger = null;
    static BrokerResources br = null;

    // -------------------------------------------------------------------
    //
    // Private define constants
    //
    // -------------------------------------------------------------------

    // Property names for configuration properties and values
    // public properties:
    // imq.audit.enabled
    //
    // private properties:
    // imq.audit.bsm.disabled
    // imq.audit.<type>.class
    public static final String AUDIT_PROP_PREFIX = CommGlobals.IMQ + ".audit.";
    public static final String AUDIT_ENABLED_PROP = AUDIT_PROP_PREFIX + "enabled";
    private static final String CLASS_PROP_SUBFIX = ".class";

    // types of MQAuditSession implementation
    public static final String BSM_TYPE = "bsm";
    public static final String LOG_TYPE = "log";

    // default values
    private static final String DEFAULT_LOG_CLASS = "com.sun.messaging.jmq.jmsserver.audit.impl.LogAuditSession";
    private static final String DEFAULT_BSM_CLASS = "com.sun.messaging.jmq.jmsserver.audit.impl.BSMAuditSession";
    private static final String MQ_AUDIT_CLASS = "com.sun.messaging.jmq.jmsserver.audit.impl.MQAuditManager";

    // Solaris Java based BSM audit interface
    private static final String BSM_CLASS = "com.sun.audit.AuditSession";

    // default value for whether BSM is disabled or not
    static boolean DEFAULT_BSM_DISABLED = true;
    static boolean bsmDisabled = DEFAULT_BSM_DISABLED;

    // indicate whether BSM audit logging is to be initiated
    // true iff
    // - auditing is licensed
    // - BSM is not disabled (by private property imq.audit.bsm.disabled)
    // - BSM library is available
    static boolean bsmAudit = false;

    // indicate whether audit records should be written in broker's log file
    static boolean logAuditEnabled = false;

    public static boolean isBSMAudit() {
        return bsmAudit;
    }

    public static boolean logAuditEnabled() {
        return logAuditEnabled;
    }

    public static void clear() {
        logger = null;
        br = null;
        auditSession = null;
    }

    public static void init() {
        logger = CommGlobals.getLogger();
        br = CommGlobals.getBrokerResources();

        // check private property
        bsmDisabled = CommGlobals.getConfig().getBooleanProperty("imq.audit.bsm.disabled", DEFAULT_BSM_DISABLED);

        if (!bsmDisabled) {
            // check whether BSM auditing is avaliable
            try {
                Class.forName(BSM_CLASS);
                bsmAudit = true;
            } catch (Throwable t) { //NOPMD
                logger.log(logger.WARNING, "BSM audit will not be available: " + t + "[" + BSM_CLASS + "]");
            }
        }
    }

    // Singleton MQAuditSession
    private static MQAuditSession auditSession = null;

    // -------------------------------------------------------------------
    //
    // Public static methods
    //
    // -------------------------------------------------------------------

    /**
     * The getAuditSession method returns a singleton instance of the MQAuditManager class which is responsible for writing
     * audit records according to what is configured and what platform specific auditing implementation is available.
     *
     * @return a reference to a MQAuditSession instance.
     */

    public static MQAuditSession getAuditSession() throws BrokerException {
        synchronized (CLASS_LOCK) {

        if (auditSession == null) {
            // license check
            // if auditing is not licensed and the imq.audit.enabled
            // property is set to true; log error and exit
            logAuditEnabled = CommGlobals.getConfig().getBooleanProperty(AUDIT_ENABLED_PROP, false);

            // Create a new audit session. May throw an audit exception.
            auditSession = createAuditSession();
        }

        // Return the audit session instance.
        return auditSession;
        }
    }

    // Create a new audit session according to the specified type.
    public static MQAuditSession getAuditSession(String type) throws BrokerException {

        String classname = null;

        if (LOG_TYPE.equals(type)) {
            classname = DEFAULT_LOG_CLASS;
        } else if (BSM_TYPE.equals(type)) {
            classname = DEFAULT_BSM_CLASS;
        } else {
            throw new BrokerException("UNEXPECTED AUDIT TYPE SPECIFIED: " + type);
        }

        String prop = AUDIT_PROP_PREFIX + type + CLASS_PROP_SUBFIX;
        classname = CommGlobals.getConfig().getProperty(prop, classname);

        MQAuditSession asession = null;
        Exception exception = null;
        try {
            if (CommGlobals.isNucleusManagedBroker()) {
                asession = CommGlobals.getHabitat().getService(MQAuditSession.class, type);
                if (asession == null) {
                    throw new ClassNotFoundException(classname);
                }
            } else {
                asession = (MQAuditSession) Class.forName(classname).getDeclaredConstructor().newInstance();
            }
        } catch (ClassNotFoundException e) {
            if (!logAuditEnabled && !bsmAudit) {
                asession = new NoAuditSession();
            } else {
                exception = e;
            }
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException | NoSuchMethodException e) {
            exception = e;
        } finally {
            if (exception != null) {
                if (exception instanceof BrokerException brokerException) {
                    throw brokerException;
                } else {
                    throw new BrokerException(br.getString(br.X_FAILED_TO_GET_AUDIT_SESSION, classname), exception);
                }
            }
        }
        return asession;
    }

    // -------------------------------------------------------------------
    //
    // Private static methods
    //
    // -------------------------------------------------------------------

    /**
     * Returns a singleton instance of the MQAuditManager class which is responsible for writing audit records according to
     * what is configured and what platform specific auditing implementation is available.
     */
    private static MQAuditSession createAuditSession() throws BrokerException {

        MQAuditSession asession = null;
        Exception exception = null;
        try {
            if (CommGlobals.isNucleusManagedBroker()) {
                asession = CommGlobals.getHabitat().getService(MQAuditSession.class, MQ_AUDIT_CLASS);
                if (asession == null) {
                    throw new ClassNotFoundException(MQ_AUDIT_CLASS);
                }
            } else {
                asession = (MQAuditSession) Class.forName(MQ_AUDIT_CLASS).getDeclaredConstructor().newInstance();
            }
        } catch (ClassNotFoundException e) {
            if (!logAuditEnabled && !bsmAudit) {
                asession = new NoAuditSession();
            } else {
                exception = e;
            }
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException | NoSuchMethodException e) {
            exception = e;
        } finally {
            if (exception != null) {
                if (exception instanceof BrokerException brokerException) {
                    throw brokerException;
                } else {
                    throw new BrokerException(br.getString(br.X_FAILED_TO_GET_AUDIT_SESSION, MQ_AUDIT_CLASS), exception);
                }
            }
        }
        return asession;
    }
}
