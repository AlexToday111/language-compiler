var makeCounter := func(start) is
    var current := start
    return func(step) is
        current := current + step
        return current
    end
end
var next := makeCounter(10), other := makeCounter(100)
print next(2), next(3), other(1)

var callbacks := []
for i in 1..3 loop
    callbacks[i] := func(offset) => i + offset
end
print callbacks[1](10), callbacks[2](10), callbacks[3](10)
