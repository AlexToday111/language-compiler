var square := func(value) => value * value
var sumSquares := func(left, right) is
    return square(left) + square(right)
end
print square(5), sumSquares(3, 4)
