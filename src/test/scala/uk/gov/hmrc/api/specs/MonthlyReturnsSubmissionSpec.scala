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
import play.api.http.Status.{BAD_REQUEST, NO_CONTENT, REQUEST_ENTITY_TOO_LARGE}
import play.api.libs.json.{JsObject, Json}
import play.api.libs.ws.StandaloneWSResponse
import uk.gov.hmrc.api.constant.AppConfig.env
import uk.gov.hmrc.api.utils.BaseSpec
import uk.gov.hmrc.api.utils.MockMonthlyReturnData.validNdjsonTestData

class MonthlyReturnsSubmissionSpec extends BaseSpec, LazyLogging {

  val isaReference: String = generateRandomZReference()
  val authToken: String    = authHelper.getAuthBearerToken(isaReference)

  Scenario(
    s"1. Verify 'submission endpoint' returns a 204 status code for a successful submission"
  ) {

    Given("I have a valid authentication and an ISA reference")

    When("I POST a submission request")
    val submissionResponse: StandaloneWSResponse =
      submissionRequest(authToken, isaManagerReference = isaReference)

    Then("A 204 status code is returned")
    submissionResponse.status shouldBe NO_CONTENT
  }

  Scenario(
    s"2. Verify submission endpoint accepts NDJSON WITHOUT a trailing newline"
  ) {

    Given("I have a valid authentication and an ISA reference")

    When("I POST a submission request without trailing newline")
    val response: StandaloneWSResponse =
      submissionRequest(
        authToken,
        isaManagerReference = isaReference,
        ndString = validNdjsonTestData().stripSuffix("\n")
      )

    Then("A 204 status code is returned")
    response.status shouldBe NO_CONTENT
  }

  Scenario(
    s"3. Verify submission endpoint accepts up to 10MB NDJSON file in a single request"
  ) {

    Given("I have a valid authentication and an ISA reference")

    When("I POST a submission request with a 10mb request body")
    val response: StandaloneWSResponse =
      submissionRequest(
        authToken,
        isaManagerReference = isaReference,
        ndString = validNdjsonTestData(5000).stripSuffix("\n")
      )

    Then("A 204 status code is returned")
    response.status shouldBe NO_CONTENT
  }

  Scenario(
    s"4. Verify submission endpoint fails to accept more than 10MB NDJSON file in a single request"
  ) {
    assume(env.environment != "local", "Skipping 10MB payload test on local environment")

    Given("I have a valid authentication and an ISA reference")

    When("I POST a submission request with over 10mb request body")
    val response: StandaloneWSResponse =
      submissionRequest(
        authToken,
        isaManagerReference = isaReference,
        ndString = validNdjsonTestData(6000).stripSuffix("\n")
      )

    Then("A 413 status code is returned")
    response.status shouldBe REQUEST_ENTITY_TOO_LARGE
  }

  Scenario(
    s"5. Verify 'submission endpoint' allows an agent with a delegated enrolment for the ISA reference"
  ) {
    Given("I am an agent with a delegated enrolment for an ISA reference")
    val agentIsaReference = generateRandomZReference()
    val agentToken        = agentAuthBearerToken(agentIsaReference)

    When("I POST a submission request as the agent")
    val response = submissionRequest(agentToken, isaManagerReference = agentIsaReference)

    Then("A 204 status code is returned")
    response.status shouldBe NO_CONTENT
  }

  Scenario(
    s"6. Verify 'submission endpoint' rejects an agent without a delegated enrolment for the ISA reference"
  ) {
    Given("I am an agent with a delegated enrolment for a different ISA reference")
    val agentIsaReference = generateRandomZReference()
    val agentToken        = agentAuthBearerToken(ZReferenceGenerator.generate())

    When("I POST a submission request as the agent")
    val response = submissionRequest(agentToken, isaManagerReference = agentIsaReference)

    assertAgentClientRelationshipNotFound(response)
  }

  Scenario("7. A submission with a row missing its NINO is rejected") {
    val validRow      = Json.parse(validNdjsonTestData().linesIterator.next()).as[JsObject]
    val invalidNdjson = Json.stringify(validRow - "nino")

    val response = submissionRequest(
      authToken,
      isaManagerReference = isaReference,
      ndString = invalidNdjson
    )

    response.status                                 shouldBe BAD_REQUEST
    (Json.parse(response.body) \ "code").as[String] shouldBe "NINO_OR_ACC_NUM_MISSING"
  }
}
