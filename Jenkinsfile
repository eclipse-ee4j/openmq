/*
 * Copyright (c) 2020 Contributors to Eclipse Foundation. All rights reserved.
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

pipeline {
  agent none

  options {
    buildDiscarder(logRotator(numToKeepStr: '20'))
  }

  stages {
    stage('Build OpenMQ Distribution') {
      agent any
      tools {
        jdk   'temurin-jdk25-latest'
      }
      steps {
        sh './mvnw -V -B                  -f mq/main         clean install -Dbuild.letter=j -Dbuild.number=${BRANCH_NAME}/${GIT_COMMIT}/${BUILD_NUMBER} -DskipSBOM'
        sh './mvnw    -B                  -f mq/distribution source:jar install -DskipSBOM'
        script {
          def junitSummary = junit testResults: '**/target/surefire-reports/*.xml,**/target/failsafe-reports/*.xml', allowEmptyResults: true
          def expectedCount = readFile(file: 'mq/main/junit-tests-expected-count.txt').trim().toInteger()
          assert junitSummary.totalCount == expectedCount: "Test count: actual=${junitSummary.totalCount}, expected=${expectedCount}"
        }
        dir('mq/dist/bundles') {
          stash name: 'built-mq', includes: 'mq.zip'
          archiveArtifacts artifacts: 'mq.zip'
        }
      }
      post {
        always {
            recordIssues tools: [ mavenConsole(), javaDoc() ], enabledForFailure: true
        }
      }
    }
  }
}

