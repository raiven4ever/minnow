--!strict
local App = require("@minnow/app")
local UI = require("@minnow/ui")
local Recall = require("@minnow/recall")

return function(draft: Recall.Settings)
    local lab = App.remember("lab", function()
        return { report = "", working = false }
    end)
    UI.link("Show default weights", function()
        draft.PARAMS = Recall.weights()
    end)
    local function run(task: Recall.Task)
        lab.working = true
        lab.report = "Computing…"
        local snapshot = table.clone(draft)
        Recall.analyze(task, snapshot, function(result)
            lab.working = false
            for key, value in snapshot do
                if draft[key] ~= value then
                    lab.report = "Settings changed. Run again for updated results."
                    return
                end
            end
            lab.report = result.report
            if result.parameters ~= "" then
                draft.PARAMS = result.parameters
            end
        end)
    end
    local enabled = not lab.working and Recall.valid(draft)
    UI.link("Evaluate predictions", function()
        run("evaluate")
    end, enabled)
    UI.link("Optimize weights", function()
        run("optimize")
    end, enabled)
    UI.link("Simulate 30 days", function()
        run("simulate")
    end, enabled)
    if lab.report ~= "" then
        UI.text(lab.report)
    end
end
