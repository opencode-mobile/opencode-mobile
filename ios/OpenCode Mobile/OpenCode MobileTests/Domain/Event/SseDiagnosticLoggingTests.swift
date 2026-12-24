import Testing
@testable import OpenCode_Mobile

struct SseDiagnosticLoggingTests {
    @Test func droppedMessage_recordsType() {
        #expect(
            SseDiagnosticLogging.droppedMessage(type: "session.usage.updated")
                == "SSE event dropped type=session.usage.updated"
        )
    }

    @Test func parseFailedMessage_recordsTypeAndLengthWithoutBody() {
        #expect(
            SseDiagnosticLogging.parseFailedMessage(#"{"type":"session.text.ended","payload":{}}"#)
                == "SSE event parse failed type=session.text.ended chars=42"
        )
        #expect(
            SseDiagnosticLogging.parseFailedMessage("not")
                == "SSE event parse failed type=- chars=3"
        )
    }

    @Test func bufferMessage_skipsMessageParts() {
        #expect(
            SseDiagnosticLogging.bufferMessage(
                for: OpencodeEvent(type: "message.part.delta", sessionID: "ses-1")
            ) == nil
        )
        #expect(
            SseDiagnosticLogging.bufferMessage(
                for: OpencodeEvent(type: "message.part.updated", sessionID: "ses-1")
            ) == nil
        )
        #expect(
            SseDiagnosticLogging.bufferMessage(
                for: OpencodeEvent(type: "message.updated", sessionID: "ses-1")
            ) == nil
        )
    }

    @Test func bufferMessage_recordsUserMessageEchoOnly() {
        let user = OpencodeEvent(
            type: "message.updated",
            sessionID: "ses-1",
            rawProperties: ["info": .dictionary(["role": .string("user"), "id": .string("msg_1")])]
        )
        #expect(
            SseDiagnosticLogging.bufferMessage(for: user)
                == "SSE event type=message.updated role=user session=ses-1 message=msg_1"
        )
        let assistant = OpencodeEvent(
            type: "message.updated",
            sessionID: "ses-1",
            rawProperties: ["info": .dictionary(["role": .string("assistant"), "id": .string("msg_2")])]
        )
        #expect(SseDiagnosticLogging.bufferMessage(for: assistant) == nil)
    }

    @Test func bufferMessage_recordsStatusMetadata() {
        let event = OpencodeEvent(
            type: "session.status",
            sessionID: "ses-1",
            rawProperties: [
                "status": .dictionary(["type": .string("busy")]),
            ]
        )
        #expect(
            SseDiagnosticLogging.bufferMessage(for: event)
                == "SSE event type=session.status session=ses-1 status=busy"
        )
    }

    @Test func bufferMessage_recordsIdleAndError() {
        #expect(
            SseDiagnosticLogging.bufferMessage(
                for: OpencodeEvent(type: "session.idle", sessionID: "ses-1")
            ) == "SSE event type=session.idle session=ses-1"
        )
        let error = OpencodeEvent(
            type: "session.error",
            sessionID: "ses-1",
            rawProperties: ["message": .string("model overloaded")]
        )
        #expect(
            SseDiagnosticLogging.bufferMessage(for: error)
                == "SSE event type=session.error session=ses-1 error=-"
        )
    }

    /// #1374: the error's name and status say what failed; its message can quote anything.
    @Test func bufferMessage_sessionErrorKeepsTheNameAndStatusWithoutTheMessage() {
        func line(_ error: [String: AnySendable]) -> String? {
            SseDiagnosticLogging.bufferMessage(
                for: OpencodeEvent(type: "session.error", sessionID: "ses-1", rawProperties: ["error": .dictionary(error)])
            )
        }
        let text = AnySendable.string("cannot read /Users/example/project")

        #expect(
            line(["name": .string("APIError"), "data": .dictionary(["message": text, "statusCode": .int(429)])])
                == "SSE event type=session.error session=ses-1 error=APIError status=429"
        )
        #expect(
            line(["type": .string("provider.rate_limit"), "message": text])
                == "SSE event type=session.error session=ses-1 error=provider.rate_limit"
        )
        #expect(line(["name": text]) == "SSE event type=session.error session=ses-1 error=-")
    }
}
