import SwiftUI

struct RootTabView: View {
    @Bindable var store: CrewSessionStore

    var body: some View {
        TabView {
            FestivalModeView(store: store)
                .tabItem { Label("Festival", systemImage: "sparkles.tv") }
            CrewMapView(store: store)
                .tabItem { Label("Map", systemImage: "map") }
            MemberListView(store: store)
                .tabItem { Label("Crew", systemImage: "person.3") }
            CrewJoinView(store: store)
                .tabItem { Label("Join", systemImage: "qrcode") }
            SettingsView(store: store)
                .tabItem { Label("Settings", systemImage: "gearshape") }
        }
    }
}
