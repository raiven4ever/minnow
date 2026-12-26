--!strict
local bind = require("./bridge").bind

export type Status = {
    paired: boolean,
    pairing: boolean,
    message: string,
    last: string,
    code: string,
    qr: string,
}

return {
    status = bind("sync.status") :: () -> Status,
    now = bind("sync.now") :: () -> (),
    revoke = bind("sync.revoke") :: () -> (),
    pair = bind("sync.pair") :: (string) -> (),
    confirm = bind("sync.confirm") :: () -> (),
    cancel = bind("sync.cancel") :: () -> (),
}
