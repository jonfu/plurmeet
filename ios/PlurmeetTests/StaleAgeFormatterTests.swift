import XCTest
@testable import Plurmeet

final class StaleAgeFormatterTests: XCTestCase {
    func testLiveUnderOneMinute() {
        let now = Date(timeIntervalSince1970: 1_700_000_000)
        let recent = now.addingTimeInterval(-30)
        XCTAssertTrue(StaleAgeFormatter.isLive(recent, now: now))
        XCTAssertEqual(StaleAgeFormatter.label(for: recent, now: now), "Live")
    }

    func testOneMinuteAgoSingular() {
        let now = Date(timeIntervalSince1970: 1_700_000_000)
        let stale = now.addingTimeInterval(-60)
        XCTAssertFalse(StaleAgeFormatter.isLive(stale, now: now))
        XCTAssertEqual(StaleAgeFormatter.label(for: stale, now: now), "(1 minute ago)")
    }

    func testMinutesAgoPlural() {
        let now = Date(timeIntervalSince1970: 1_700_000_000)
        let stale = now.addingTimeInterval(-12 * 60)
        XCTAssertEqual(StaleAgeFormatter.label(for: stale, now: now), "(12 minutes ago)")
        XCTAssertEqual(
            StaleAgeFormatter.annotatedName("Alex", lastKnownAt: stale, now: now),
            "Alex (12 minutes ago)"
        )
        XCTAssertEqual(
            StaleAgeFormatter.memberListAgeLine(lastKnownAt: stale, now: now),
            "Last known (12 minutes ago)"
        )
    }

    func testUnknownNeverLooksLive() {
        XCTAssertEqual(
            StaleAgeFormatter.annotatedName("Sam", lastKnownAt: nil),
            "Sam (unknown)"
        )
    }
}
