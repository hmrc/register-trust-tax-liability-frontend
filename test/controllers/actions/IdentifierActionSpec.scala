/*
 * Copyright 2026 HM Revenue & Customs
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

package controllers.actions

import base.SpecBase
import config.FrontendAppConfig
import models.requests.IdentifierRequest
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.when
import play.api.mvc.*
import play.api.test.Helpers.*
import uk.gov.hmrc.auth.core.retrieve.Retrieval
import uk.gov.hmrc.auth.core.{AffinityGroup, AuthConnector, Enrolments, MissingBearerToken}

import scala.concurrent.Future

class IdentifierActionSpec extends SpecBase {

  private val mockAuthConnector: AuthConnector = mock[AuthConnector]

  private val appConfig: FrontendAppConfig = injector.instanceOf[FrontendAppConfig]

  private def identifierAction: IdentifierAction = {
    val parser: BodyParsers.Default = injector.instanceOf[BodyParsers.Default]
    val trustsAuth                  = new TrustsAuthorisedFunctions(mockAuthConnector, appConfig)
    new IdentifierAction(parser, trustsAuth, appConfig)
  }

  class Harness(identifierAction: IdentifierAction) {
    def onPageLoad(): Action[AnyContent] = identifierAction(_ => Results.Ok)
  }

  "IdentifierAction" must {

    "allow requests that are already IdentifierRequest to proceed" in {
      when(mockAuthConnector.authorise(any(), any[Retrieval[?]]())(using any(), any()))
        .thenReturn(Future.failed(MissingBearerToken()))

      val idRequest = IdentifierRequest(
        fakeRequest,
        "id",
        AffinityGroup.Organisation,
        Enrolments(Set()),
        None
      )

      val controller = new Harness(identifierAction)
      val result     = controller.onPageLoad()(idRequest)

      status(result) mustBe SEE_OTHER
    }

    "redirect normal requests to login" in {
      when(mockAuthConnector.authorise(any(), any[Retrieval[?]]())(using any(), any()))
        .thenReturn(Future.failed(MissingBearerToken()))

      val controller = new Harness(identifierAction)
      val result     = controller.onPageLoad()(fakeRequest)

      status(result)               mustBe SEE_OTHER
      redirectLocation(result).value must startWith(appConfig.loginUrl)
    }

    "composeAction should redirect unauthenticated requests to login" in {
      when(mockAuthConnector.authorise(any(), any())(using any(), any()))
        .thenReturn(Future.failed(MissingBearerToken()))

      val action                              = identifierAction
      val actionBuilder: DefaultActionBuilder = injector.instanceOf[DefaultActionBuilder]
      val inner: Action[AnyContent]           = actionBuilder(_ => Results.Ok)
      val composed: Action[AnyContent]        = action.composeAction(inner)

      val result = composed(fakeRequest)

      status(result)               mustBe SEE_OTHER
      redirectLocation(result).value must startWith(appConfig.loginUrl)
    }

    "pass through a request that is already an IdentifierRequest" in {
      val idRequest = IdentifierRequest(
        fakeRequest,
        "id",
        AffinityGroup.Organisation,
        Enrolments(Set()),
        None
      )

      var blockCalled = false

      val result = identifierAction.invokeBlock(
        idRequest,
        request => {
          blockCalled = true

          request.identifier    mustBe "id"
          request.affinityGroup mustBe AffinityGroup.Organisation
          request.enrolments    mustBe Enrolments(Set())
          request.agentARN      mustBe None

          Future.successful(Results.Ok("Request accepted"))
        }
      )

      status(result)          mustBe OK
      contentAsString(result) mustBe "Request accepted"
      blockCalled             mustBe true
    }

    "redirect a normal request to login without invoking the block" in {
      var blockCalled = false

      val result = identifierAction.invokeBlock(
        fakeRequest,
        _ => {
          blockCalled = true
          Future.successful(Results.Ok)
        }
      )

      status(result)               mustBe SEE_OTHER
      redirectLocation(result).value must startWith(appConfig.loginUrl)
      blockCalled                  mustBe false
    }

    "return the result produced by the action block" in {
      val idRequest = IdentifierRequest(
        fakeRequest,
        "id",
        AffinityGroup.Agent,
        Enrolments(Set()),
        Some("ARN123456")
      )

      val result = identifierAction.invokeBlock(
        idRequest,
        request => {
          request.agentARN mustBe Some("ARN123456")
          Future.successful(Results.BadRequest("Invalid request"))
        }
      )

      status(result)          mustBe BAD_REQUEST
      contentAsString(result) mustBe "Invalid request"
    }

    "expose the configured body parser and execution context" in {
      val parser     = injector.instanceOf[BodyParsers.Default]
      val trustsAuth = new TrustsAuthorisedFunctions(mockAuthConnector, appConfig)

      val action = new IdentifierAction(parser, trustsAuth, appConfig)

      action.parser           mustBe parser
      action.executionContext mustBe executionContext
    }

    "compose an action using the underlying parser and execution context" in {
      val action: IdentifierAction = identifierAction

      val actionBuilder: DefaultActionBuilder =
        injector.instanceOf[DefaultActionBuilder]

      val inner: Action[AnyContent] =
        actionBuilder((_: Request[AnyContent]) => Results.Ok)

      val composed: Action[AnyContent] =
        action.composeAction(inner)

      composed.parser           mustBe inner.parser
      composed.executionContext mustBe inner.executionContext
    }
  }

}
