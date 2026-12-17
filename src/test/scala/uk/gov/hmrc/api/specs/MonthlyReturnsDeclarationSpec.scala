/*
 * Copyright 2025 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package uk.gov.hmrc.api.specs

import com.typesafe.scalalogging.LazyLogging
import play.api.http.Status.{NO_CONTENT, OK}
import play.api.libs.json.Json
import uk.gov.hmrc.api.constant.AppConfig.env
import uk.gov.hmrc.api.utils.BaseSpec

class MonthlyReturnsDeclarationSpec extends BaseSpec, LazyLogging {

  Scenario(
    s"1. Verify 'declaration endpoint' returns a 200 status code for a successful request"
  ) {
    Given("I have a valid authentication and an ISA reference")
    val isaReference      = generateRandomZReference()
    val authToken: String = authHelper.getAuthBearerToken(isaReference)

    And("I have submitted monthly return data")
    val submissionResponse = submissionRequest(authToken, isaManagerReference = isaReference)
    submissionResponse.status shouldBe NO_CONTENT

    When("I POST a declaration request")
    val response = declarationRequest(authToken, isaReference)

    Then("A 200 status code is returned")
    response.status shouldBe OK
    val body = Json.parse(response.body)
    (body \ "boxId").asOpt[String] shouldBe empty
  }

  Scenario(
    s"2. Verify 'declaration endpoint' returns a 200 status code and successfully returns a boxId"
  ) {
    Given("I have a valid authentication and an ISA reference")
    val isaReference      = generateRandomZReference()
    val authToken: String = authHelper.getAuthBearerToken(isaReference)

    Given("A client application and PPNS box is created")
    if (env.environment == "local") {
      createClientApplication(authToken)
      createNotificationBoxAndSubscribe(authToken)
    }

    And("I have submitted monthly return data")
    val submissionResponse = submissionRequest(authToken, isaManagerReference = isaReference)
    submissionResponse.status shouldBe NO_CONTENT

    When("I POST a declaration request")
    val response = declarationRequest(authToken, isaReference)

    Then("A 200 status code is returned")
    response.status shouldBe OK
    val body = Json.parse(response.body)
    if (env.environment == "local") {
      (body \ "boxId").asOpt[String] should not be empty
    }
  }

  Scenario(
    s"3. Verify 'declaration endpoint' returns a 200 status code for a nil return"
  ) {

    Given("I have a valid authentication and an ISA reference")
    val isaReference      = generateRandomZReference()
    val authToken: String = authHelper.getAuthBearerToken(isaReference)

    When("I POST a declaration request for a nil return")
    val response = declarationRequest(authToken, isaReference, nilReturn = true)

    Then("A 200 status code is returned")
    response.status shouldBe OK
  }

  Scenario(
    s"4. Verify 'declaration endpoint' allows an agent with a delegated enrolment for the ISA reference"
  ) {
    Given("I am an agent with a delegated enrolment for an ISA reference")
    val isaReference = generateRandomZReference()
    val agentToken   = agentAuthBearerToken(isaReference)

    When("I POST a declaration request for a nil return as the agent")
    val response = declarationRequest(agentToken, isaReference, nilReturn = true)

    Then("A 200 status code is returned")
    response.status shouldBe OK
  }

  Scenario(
    s"5. Verify 'declaration endpoint' rejects an agent without a delegated enrolment for the ISA reference"
  ) {
    Given("I am an agent with a delegated enrolment for a different ISA reference")
    val isaReference = generateRandomZReference()
    val agentToken   = agentAuthBearerToken(ZReferenceGenerator.generate())

    When("I POST a declaration request for a nil return as the agent")
    val response = declarationRequest(agentToken, isaReference, nilReturn = true)

    assertAgentClientRelationshipNotFound(response)
  }

  Scenario("6. A nil declaration is accepted before NPS rejects it for Z1500") {
    val isaReference = "Z1500"
    val authToken    = authHelper.getAuthBearerToken(isaReference)
    disaReturnsService.cleanupMonthlyReturns(isaReference).status           shouldBe NO_CONTENT
    disaReturnsService.setClock(isaReference, declarationPeriodDate).status shouldBe NO_CONTENT

    try {
      // The API queues the declaration and the NPS stub returns 500 when the worker processes Z1500
      val response = declarationRequest(authToken, isaReference, nilReturn = true)
      response.status shouldBe OK
    } finally disaReturnsService.deleteOverrides(Seq(isaReference)).status shouldBe NO_CONTENT
  }
}
