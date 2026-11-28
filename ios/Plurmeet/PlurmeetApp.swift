import SwiftUI

@main
struct PlurmeetApp: App {
    @State private var store = CrewSessionStore()

    var body: some Scene {
        WindowGroup {
            RootTabView(store: store)
        }
    }
}
