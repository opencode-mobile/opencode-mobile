/// The glyph set, one case per id in `icons.json`. A test fails when the two differ.
public enum DSGlyph: String, CaseIterable, Sendable {
    case chevronRight, chevronLeft, chevronDown, chevronUp, arrowLeft, arrowRight, check, close, plus, minus,
        search, settings, user, home, star, heart, bell, trash, edit, more, moreVertical, info, warning,
        error, success, failed, menu, calendar, clock, copy, eye, eyeOff, lock, mail, image, download, share,
        sliders, filter, grip, externalLink, folder, file, bookmark, send, refresh, grid, list, sun, moon,
        palette, card, pin, phone, camera, mic, play, pause, bolt, shield, chart, inbox, logOut, globe, target, paperclip, stop,
        library, devices, plusCircle, verified, music, pullRequest, pullRequestDraft, compose, focus, chevronsUpDown,
        note, priority, circle, circleDashed, gift, users, transfer, bank, zoomIn, zoomOut, map, sidebar,
        arrowUp, arrowDown, blockUp, blockDown, triangleUp, triangleDown, comment, reply, shareArrow,
        returnArrow, thumbsUp, thumbsDown, award, sparkles, translate, help, history, mailOpen,
        shuffle, loop, previousTrack, nextTrack, queue, downloadCircle, bag, tag, ticket,
        receipt, percent, parcel, ruler, shirt, banknote, coins, lockOpen, calendarClock,
        plane, bus, bike, glass, mobile, cursor, swap, seal
}
