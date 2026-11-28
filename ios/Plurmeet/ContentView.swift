import SwiftUI

/// Kept for Xcode template familiarity; app entry uses `RootTabView`.
struct ContentView: View {
    @Bindable var store: CrewSessionStore

    var body: some View {
        RootTabView(store: store)
    }
}

#Preview {
    ContentView(store: CrewSessionStore())
}
